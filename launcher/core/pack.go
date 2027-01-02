package core

import (
	"context"
	"encoding/json"
	"fmt"
	"io/fs"
	"net/url"
	"os"
	"path"
	"path/filepath"
	"regexp"
	"runtime"
	"slices"
	"sort"
	"strings"
	"sync/atomic"
	"time"

	"github.com/BurntSushi/toml"
)

// Pack is a packwiz pack, fully read and checked against its hashes.
type Pack struct {
	Name, Version       string
	IndexHash           string
	Minecraft, NeoForge string
	Files               []PackFile
	Options             []Option
}

// HasPackUpdate reports whether an installed pack differs from the latest pack
// online, either by version string or by index.toml hash.
func HasPackUpdate(installedVersion, installedHash, latestVersion, latestHash string) bool {
	if installedVersion == "" {
		return false
	}
	if latestVersion != "" && latestVersion != installedVersion {
		return true
	}
	return latestHash != "" && !strings.EqualFold(latestHash, installedHash)
}

// PackFile is one file the pack wants in the game folder.
type PackFile struct {
	Path        string // slash path inside the game folder
	URL         string
	Format, Sum string
	Preserve    bool   // only written if missing; the player's copy wins
	Config      bool   // the server changes these itself, so only a new version from the pack replaces them
	Optional    string // ID of the optional mod it belongs to, "" for always
}

// Option is an optional mod the player can tick. It can be several files; the
// pack marks those by giving them the same option description.
type Option struct {
	ID, Label, Detail string
}

// notOnMac lists optional mods that can't run there: Voxy needs OpenGL 4.6 and
// macOS stops at 4.1.
var notOnMac = []string{"voxy"}

// notInBeta lists optional mod IDs hidden and skipped in beta builds.
// IDs match parseOption (lowercased label before the colon).
var notInBeta = []string{"voxy", "sound physics"}

func available(o Option) bool {
	if runtime.GOOS == "darwin" && slices.Contains(notOnMac, o.ID) {
		return false
	}
	return !IsBeta() || !slices.Contains(notInBeta, o.ID)
}

type packToml struct {
	Name    string `toml:"name"`
	Version string `toml:"version"`
	Index   struct {
		File   string `toml:"file"`
		Format string `toml:"hash-format"`
		Hash   string `toml:"hash"`
	} `toml:"index"`
	Versions map[string]string `toml:"versions"`
}

type indexToml struct {
	Format string `toml:"hash-format"`
	Files  []struct {
		File     string `toml:"file"`
		Hash     string `toml:"hash"`
		Format   string `toml:"hash-format"`
		Alias    string `toml:"alias"`
		Metafile bool   `toml:"metafile"`
		Preserve bool   `toml:"preserve"`
	} `toml:"files"`
}

type metaToml struct {
	Name     string `toml:"name"`
	Filename string `toml:"filename"`
	Side     string `toml:"side"`
	Download struct {
		URL    string `toml:"url"`
		Format string `toml:"hash-format"`
		Hash   string `toml:"hash"`
	} `toml:"download"`
	Option struct {
		Optional    bool   `toml:"optional"`
		Description string `toml:"description"`
	} `toml:"option"`
}

var versionRE = regexp.MustCompile(`^[0-9A-Za-z][0-9A-Za-z.+_-]*$`)

func resolve(base, rel string) (string, error) {
	b, err := url.Parse(base)
	if err != nil {
		return "", err
	}
	if _, err := safeJoin(".", rel); err != nil {
		return "", err
	}
	b.Path = path.Join(path.Dir(b.Path), rel)
	b.RawPath = ""
	return b.String(), nil
}

// FetchPack reads the player pack (skipping side = "server" entries). cacheDir
// keeps metadata files by hash, so an unchanged pack costs two small requests.
func FetchPack(ctx context.Context, packURL, cacheDir string) (*Pack, error) {
	return fetchPackWithSide(ctx, packURL, cacheDir, false)
}

// FetchServerPack reads the server pack, keeping side = "server" entries so
// server-only mods (like auth plugins) are never silently skipped.
func FetchServerPack(ctx context.Context, packURL, cacheDir string) (*Pack, error) {
	return fetchPackWithSide(ctx, packURL, cacheDir, true)
}

func fetchPackWithSide(ctx context.Context, packURL, cacheDir string, includeServer bool) (*Pack, error) {
	p, err := fetchPack(ctx, packURL, cacheDir, "", includeServer)
	if err != nil && strings.Contains(err.Error(), "doesn't match") {
		// Right after a pack update the web cache can mix old and new files.
		p, err = fetchPack(ctx, packURL, cacheDir, fmt.Sprintf("?t=%d", time.Now().Unix()), includeServer)
	}
	return p, err
}

func fetchPack(ctx context.Context, packURL, cacheDir, bust string, includeServer bool) (*Pack, error) {
	raw, err := fetchBytes(ctx, packURL+bust)
	if err != nil {
		return nil, err
	}
	var pt packToml
	if err := toml.Unmarshal(raw, &pt); err != nil {
		return nil, fmt.Errorf("pack.toml: %w", err)
	}
	p := &Pack{Name: pt.Name, Version: pt.Version, IndexHash: strings.ToLower(pt.Index.Hash), Minecraft: pt.Versions["minecraft"], NeoForge: pt.Versions["neoforge"]}
	if !versionRE.MatchString(p.Minecraft) || !versionRE.MatchString(p.NeoForge) {
		return nil, fmt.Errorf("pack.toml has no usable minecraft and neoforge versions")
	}

	get := func(ctx context.Context, rel, format, want string) ([]byte, error) {
		cached := ""
		if isHexHash(want) {
			cached = filepath.Join(cacheDir, strings.ToLower(want))
			if b, err := os.ReadFile(cached); err == nil {
				if sum, err := hashBytes(format, b); err == nil && strings.EqualFold(sum, want) {
					return b, nil
				}
			}
		}
		u, err := resolve(packURL, rel)
		if err != nil {
			return nil, err
		}
		b, err := fetchBytes(ctx, u+bust)
		if err != nil {
			return nil, err
		}
		sum, err := hashBytes(format, b)
		if err != nil {
			return nil, err
		}
		if !strings.EqualFold(sum, want) {
			return nil, fmt.Errorf("%s doesn't match the pack's hash", rel)
		}
		if cached != "" {
			_ = writeFileAtomic(cached, b)
		}
		return b, nil
	}

	raw, err = get(ctx, pt.Index.File, pt.Index.Format, pt.Index.Hash)
	if err != nil {
		return nil, err
	}
	var idx indexToml
	if err := toml.Unmarshal(raw, &idx); err != nil {
		return nil, fmt.Errorf("index.toml: %w", err)
	}

	files := make([]*PackFile, len(idx.Files))
	descs := make([]string, len(idx.Files))
	nums := make([]int, len(idx.Files))
	for i := range nums {
		nums[i] = i
	}
	err = parallel(ctx, 8, nums, func(ctx context.Context, i int) error {
		f := idx.Files[i]
		format := f.Format
		if format == "" {
			format = idx.Format
		}
		// Paths in the index are relative to the index file.
		rel := path.Join(path.Dir(pt.Index.File), f.File)
		if !f.Metafile {
			u, err := resolve(packURL, rel)
			if err != nil {
				return err
			}
			dest := f.File
			if f.Alias != "" {
				dest = f.Alias
			}
			files[i] = &PackFile{Path: dest, URL: u + bust, Format: format, Sum: f.Hash, Preserve: f.Preserve}
			return nil
		}
		b, err := get(ctx, rel, format, f.Hash)
		if err != nil {
			return err
		}
		var m metaToml
		if err := toml.Unmarshal(b, &m); err != nil {
			return fmt.Errorf("%s: %w", f.File, err)
		}
		if m.Side == "server" && !includeServer {
			return nil
		}
		if m.Download.URL == "" {
			return fmt.Errorf("%s has no direct download link", f.File)
		}
		pf := &PackFile{Path: path.Join(path.Dir(f.File), m.Filename), URL: m.Download.URL,
			Format: m.Download.Format, Sum: m.Download.Hash, Preserve: f.Preserve}
		if m.Option.Optional {
			descs[i] = m.Option.Description
			if descs[i] == "" {
				descs[i] = m.Name
			}
		}
		files[i] = pf
		return nil
	})
	if err != nil {
		return nil, err
	}

	seen := map[string]bool{}
	options := map[string]bool{}
	for i, f := range files {
		if f == nil {
			continue
		}
		if _, err := safeJoin(".", f.Path); err != nil {
			return nil, err
		}
		if _, err := newHash(f.Format); err != nil {
			return nil, fmt.Errorf("%s: %w", f.Path, err)
		}
		if !isHexHash(f.Sum) {
			return nil, fmt.Errorf("%s has an invalid hash", f.Path)
		}
		key := strings.ToLower(f.Path)
		if seen[key] {
			return nil, fmt.Errorf("the pack lists %s twice", f.Path)
		}
		seen[key] = true
		if d := descs[i]; d != "" {
			c := parseOption(d)
			if !available(c) {
				continue
			}
			f.Optional = c.ID
			if !options[c.ID] {
				options[c.ID] = true
				p.Options = append(p.Options, c)
			}
		}
		p.Files = append(p.Files, *f)
	}
	sort.Slice(p.Options, func(i, j int) bool { return p.Options[i].Label < p.Options[j].Label })
	return p, nil
}

var parens = regexp.MustCompile(`\s*\([^)]*\)`)

// parseOption turns "Voxy set (A + B): far view distance." into a label and
// a detail. The label doubles as the ID, so rewording the rest is harmless.
func parseOption(desc string) Option {
	label, detail, _ := strings.Cut(desc, ":")
	label = strings.TrimSpace(parens.ReplaceAllString(label, ""))
	detail = strings.TrimSpace(detail)
	if detail != "" {
		detail = strings.ToUpper(detail[:1]) + detail[1:]
	}
	return Option{ID: strings.ToLower(label), Label: label, Detail: detail}
}

// state remembers which files the launcher put in the game folder, so it only
// ever deletes its own files.
type state struct {
	Version   string               `json:"version"`
	IndexHash string               `json:"indexHash,omitempty"`
	Files     map[string]stateFile `json:"files"`
}

type stateFile struct {
	Sum      string `json:"sum"`
	Size     int64  `json:"size"`
	MTime    int64  `json:"mtime"`
	Preserve bool   `json:"preserve,omitempty"`
	Config   bool   `json:"config,omitempty"`
}

// changed reports whether a file is no longer the one we wrote.
func changed(path string, old stateFile) bool {
	info, err := os.Stat(path)
	return err == nil && (info.Size() != old.Size || info.ModTime().UnixNano() != old.MTime)
}

func loadState(p string) state {
	var s state
	if b, err := os.ReadFile(p); err == nil {
		_ = json.Unmarshal(b, &s)
	}
	if s.Files == nil {
		s.Files = map[string]stateFile{}
	}
	return s
}

func (s state) save(p string) error {
	b, err := json.MarshalIndent(s, "", " ")
	if err != nil {
		return err
	}
	return writeFileAtomic(p, b)
}

// SyncResult says what changed.
type SyncResult struct{ Downloaded, Removed int }

// Sync makes the game folder match the pack. With verify, every file is
// hashed again instead of trusting its size and date.
func Sync(ctx context.Context, p *Pack, optional []string, gameDir, statePath, tmpDir string, verify bool, report func(Progress)) (SyncResult, error) {
	var res SyncResult
	st := loadState(statePath)
	want := map[string]bool{}
	var todo []PackFile
	report(Progress{Step: "Checking your mods"})
	for _, f := range p.Files {
		if f.Optional != "" && !slices.Contains(optional, f.Optional) {
			continue
		}
		want[f.Path] = true
		dest, err := safeJoin(gameDir, f.Path)
		if err != nil {
			return res, err
		}
		info, err := os.Stat(dest)
		if err == nil {
			if f.Preserve {
				continue
			}
			old, known := st.Files[f.Path]
			if f.Config && known && strings.EqualFold(old.Sum, f.Sum) {
				continue
			}
			same := known && strings.EqualFold(old.Sum, f.Sum) && old.Size == info.Size() && old.MTime == info.ModTime().UnixNano()
			if same && !verify {
				continue
			}
			if sum, err := hashFile(f.Format, dest); err == nil && strings.EqualFold(sum, f.Sum) {
				st.Files[f.Path] = record(f, info)
				continue
			}
		}
		todo = append(todo, f)
	}

	// Download everything first. The game folder only changes once all of it is here.
	if err := os.MkdirAll(tmpDir, 0o755); err != nil {
		return res, err
	}
	// Files that are the same are downloaded once, because Windows doesn't let
	// two downloads write to one place.
	var fetch []PackFile
	sums := map[string]bool{}
	for _, f := range todo {
		if sum := strings.ToLower(f.Sum); !sums[sum] {
			sums[sum] = true
			fetch = append(fetch, f)
		}
	}
	var bytes, count atomic.Int64
	show := func() {
		report(Progress{Step: fmt.Sprintf("Downloading files: %d of %d (%d MB)", count.Load(), len(sums), bytes.Load()>>20),
			Done: count.Load(), Total: int64(len(sums))})
	}
	var lastShow atomic.Int64
	err := parallel(ctx, 6, fetch, func(ctx context.Context, f PackFile) error {
		if !isHexHash(f.Sum) {
			return fmt.Errorf("%s: invalid hash", path.Base(f.Path))
		}
		tmp := filepath.Join(tmpDir, strings.ToLower(f.Sum))
		if sum, err := hashFile(f.Format, tmp); err != nil || !strings.EqualFold(sum, f.Sum) {
			err := download(ctx, f.URL, tmp, f.Format, f.Sum, func(n int64) {
				bytes.Add(n)
				now := time.Now().UnixMilli()
				if last := lastShow.Load(); now-last > 100 && lastShow.CompareAndSwap(last, now) {
					show()
				}
			})
			if err != nil {
				return fmt.Errorf("%s: %w", path.Base(f.Path), err)
			}
		}
		count.Add(1)
		show()
		return nil
	})
	if err != nil {
		return res, err
	}

	if err := st.save(statePath); err != nil { // the folder is ours from here on
		return res, err
	}
	for _, f := range todo {
		dest, _ := safeJoin(gameDir, f.Path)
		if err := os.MkdirAll(filepath.Dir(dest), 0o755); err != nil {
			return res, err
		}
		if old, ours := st.Files[f.Path]; !ours || f.Config && changed(dest, old) {
			if _, err := os.Lstat(dest); err == nil {
				if err := setAside(dest); err != nil {
					return res, inUse(err)
				}
			}
		}
		if err := copyFile(filepath.Join(tmpDir, strings.ToLower(f.Sum)), dest); err != nil {
			_ = st.save(statePath)
			return res, inUse(err)
		}
		info, err := os.Stat(dest)
		if err != nil {
			return res, err
		}
		st.Files[f.Path] = record(f, info)
		res.Downloaded++
	}
	for rel, old := range st.Files {
		if want[rel] {
			continue
		}
		if !old.Preserve {
			dest, err := safeJoin(gameDir, rel)
			if err != nil {
				return res, err
			}
			remove := os.Remove
			if old.Config && changed(dest, old) {
				remove = setAside
			}
			if err := remove(dest); err != nil && !os.IsNotExist(err) {
				_ = st.save(statePath)
				return res, inUse(err)
			}
			res.Removed++
		}
		delete(st.Files, rel)
	}
	st.Version = p.Version
	st.IndexHash = p.IndexHash
	if err := st.save(statePath); err != nil {
		return res, err
	}
	os.RemoveAll(tmpDir)
	return res, nil
}

func record(f PackFile, info fs.FileInfo) stateFile {
	return stateFile{Sum: f.Sum, Size: info.Size(), MTime: info.ModTime().UnixNano(), Preserve: f.Preserve, Config: f.Config}
}

func inUse(err error) error {
	return &UserError{Msg: "A mod file couldn't be replaced. Close Minecraft if it's running, then try again.", Err: err}
}
