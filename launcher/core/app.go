package core

import (
	"cmp"
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"os"
	"path/filepath"
	"slices"
	"strconv"
	"strings"
	"time"
)

const (
	DefaultPackURL = "https://raw.githubusercontent.com/SpikemenDan/neoplex/main/pack/packwiz/pack.toml"
	ReleasesURL    = "https://github.com/SpikemenDan/neoplex/releases/latest"
	DownloadURL    = "https://www.minecraft.net/download"
	tagPrefix      = "launcher-v"

	// OpenLauncherAction is a UserError.URL that opens the Minecraft Launcher.
	OpenLauncherAction = "action:open-launcher"

	// UpdatedArg tells a new version that an update started it.
	UpdatedArg = "--updated"
)

// Settings are the player's choices.
type Settings struct {
	Optional []string `json:"optional"` // IDs of the optional mods that are on
	MemoryMB int      `json:"memoryMB"`

	GameDir      string `json:"gameDir,omitempty"`      // "" until the player confirms one
	MinecraftDir string `json:"minecraftDir,omitempty"` // "" for the usual place
	PackBranch   string `json:"packBranch,omitempty"`   // beta channel only; "" uses default branch

	KeysFixed bool `json:"keysFixed,omitempty"` // how 1.3.1 to 1.3.3 said that the first 3 are done
	KeysDone  int  `json:"keysDone,omitempty"`  // how many of keyFixes are done
}

// App holds the folders. Nothing outside DataDir, MinecraftDir and GameDir is touched.
type App struct {
	DataDir      string
	MinecraftDir string
	PackURL      string
	Icon         string // profile picture as a data URI
	Settings     Settings

	launcherRunning func() bool
	ownJava         bool // don't borrow the Minecraft Launcher's Java
	logFile         *os.File
}

// packURL can be pointed at a pack that isn't published yet, for testing.
func packURL() string {
	if v := os.Getenv("NEOPLEX_PACK_URL"); v != "" {
		return v
	}
	return DefaultPackURLForChannel()
}

func New(icon string) (*App, error) {
	cfg, err := os.UserConfigDir()
	if err != nil {
		return nil, err
	}
	a := &App{DataDir: filepath.Join(cfg, FolderName()), MinecraftDir: minecraftDir(cfg), PackURL: packURL(),
		Icon: icon, launcherRunning: launcherRunning}
	if err := os.MkdirAll(a.DataDir, 0o755); err != nil {
		return nil, err
	}
	a.openLog()
	onBusy = func(err error, wait time.Duration) { a.Log("%v, waiting %v", err, wait.Round(time.Second)) }
	if b, err := os.ReadFile(a.settingsPath()); err == nil {
		_ = json.Unmarshal(b, &a.Settings)
	}
	if a.Settings.MinecraftDir != "" {
		a.MinecraftDir = a.Settings.MinecraftDir
	}
	if a.Settings.MemoryMB < 2048 || a.Settings.MemoryMB > 32768 {
		a.Settings.MemoryMB = SuggestMemory(totalMemoryMB())
	}
	if IsBeta() && os.Getenv("NEOPLEX_PACK_URL") == "" {
		a.PackURL = PackURLForBranch(a.PackBranch())
	}
	if !IsBeta() {
		a.adoptOldInstall()
	}
	return a, nil
}

// adoptOldInstall keeps installs made by test versions, which had their list
// of files in DataDir.
func (a *App) adoptOldInstall() {
	old := filepath.Join(a.DataDir, "installed.json")
	if _, err := os.Stat(old); err != nil {
		return
	}
	if _, err := os.Stat(a.GameDir()); err == nil && os.Rename(old, a.statePath()) == nil {
		a.Settings.GameDir = a.GameDir()
		_ = a.SaveSettings()
	}
}

func (a *App) LogPath() string      { return filepath.Join(a.DataDir, "launcher.log") }
func (a *App) settingsPath() string { return filepath.Join(a.DataDir, "settings.json") }
func (a *App) statePath() string    { return filepath.Join(a.GameDir(), stateFileName()) }
func (a *App) markerPath() string   { return filepath.Join(a.DataDir, "neoforge.json") }
func (a *App) cacheDir() string     { return filepath.Join(a.DataDir, "cache") }

func (a *App) openLog() {
	if i, err := os.Stat(a.LogPath()); err == nil && i.Size() > 2<<20 {
		os.Remove(a.LogPath())
	}
	a.logFile, _ = os.OpenFile(a.LogPath(), os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o644)
}

func (a *App) SaveSettings() error {
	b, _ := json.MarshalIndent(a.Settings, "", "  ")
	return writeFileAtomic(a.settingsPath(), b)
}

func (a *App) Log(format string, v ...any) {
	if a.logFile != nil {
		fmt.Fprintf(a.logFile, time.Now().Format("2006-01-02 15:04:05 ")+format+"\n", v...)
	}
}

// PackBranch returns the active pack branch for this launcher.
func (a *App) PackBranch() string {
	if IsBeta() && ValidBranch(a.Settings.PackBranch) {
		return a.Settings.PackBranch
	}
	return PackBranch()
}

// SetPackBranch switches the beta launcher's pack branch and persists it.
func (a *App) SetPackBranch(branch string) error {
	if !IsBeta() {
		return nil
	}
	if !ValidBranch(branch) {
		branch = PackBranch()
	}
	a.Settings.PackBranch = branch
	if os.Getenv("NEOPLEX_PACK_URL") == "" {
		a.PackURL = PackURLForBranch(branch)
	}
	return a.SaveSettings()
}

// InstalledVersion is the pack version on disk, "" before the first install.
func (a *App) InstalledVersion() string { return loadState(a.statePath()).Version }

// FetchPack reads the current pack.
func (a *App) FetchPack(ctx context.Context) (*Pack, error) {
	return FetchPack(ctx, a.PackURL, a.cacheDir())
}

// checkFor is how long a look for updates may hold up someone who can play
// without one.
var checkFor = 20 * time.Second

// checkPack reads the current pack before playing. If canPlay, it soon gives
// up; ctx is still fine then.
func (a *App) checkPack(ctx context.Context, canPlay bool) (*Pack, error) {
	if canPlay {
		var cancel context.CancelFunc
		ctx, cancel = context.WithTimeout(ctx, checkFor)
		defer cancel()
	}
	return a.FetchPack(ctx)
}

// SuggestMemory leaves room for Windows on small PCs.
func SuggestMemory(totalMB int) int {
	switch {
	case totalMB <= 0:
		return 6144
	case totalMB < 10000:
		return 4096
	case totalMB < 15000:
		return 5120
	case totalMB < 30000:
		return 6144
	}
	return 8192
}

// Prepare does everything up to opening the Minecraft Launcher. The returned
// note is non-empty when the update check failed but an older install is fine.
func (a *App) Prepare(ctx context.Context, verify bool, report func(Progress)) (note string, err error) {
	defer func() {
		if err != nil {
			a.Log("failed: %v", err)
		}
	}()
	if len(existingProfileFiles(a.MinecraftDir)) == 0 {
		if !LauncherInstalled() {
			return "", errNoLauncher()
		}
		return "", errNoProfiles()
	}
	if err := CheckGameDir(a.GameDir()); err != nil {
		return "", err
	}
	report(Progress{Step: "Checking for updates"})
	pack, err := a.checkPack(ctx, !verify && a.InstalledVersion() != "" && a.installedNeoForge() != "")
	if err != nil {
		if ctx.Err() != nil {
			return "", ctx.Err()
		}
		a.Log("update check failed: %v", err)
		if v, neo := a.InstalledVersion(), a.installedNeoForge(); v != "" && neo != "" && !verify {
			return "Couldn't check for updates, so this is still pack " + v + ".", a.updateProfiles(a.spec(neo))
		}
		return "", &UserError{Msg: "Couldn't reach the Neoplex pack. Check your internet connection and try again.", Err: err}
	}
	a.Log("pack %s, neoforge %s, optional %q, memory %d", pack.Version, pack.NeoForge, a.Settings.Optional, a.Settings.MemoryMB)

	if verify || !neoReady(a.MinecraftDir, pack.NeoForge, a.markerPath()) {
		if err := a.installNeoForge(ctx, pack.NeoForge, verify, report); err != nil {
			return "", explain("NeoForge couldn't be installed.", err)
		}
	}
	res, err := Sync(ctx, pack, a.Settings.Optional, a.GameDir(), a.statePath(), filepath.Join(a.DataDir, "tmp-mods"), verify, report)
	if err != nil {
		return "", explain("The mods couldn't be updated.", err)
	}
	a.Log("mods: %d downloaded, %d removed", res.Downloaded, res.Removed)

	a.fixKeys()

	report(Progress{Step: "Setting up the Neoplex profile"})
	return "", a.updateProfiles(a.spec(pack.NeoForge))
}

func (a *App) spec(neo string) profileSpec {
	return profileSpec{Name: ProfileName(), VersionID: "neoforge-" + neo, GameDir: a.GameDir(), Icon: a.Icon, MemoryMB: a.Settings.MemoryMB}
}

// installedNeoForge is the version our last install left in .minecraft, "" if
// it's missing or damaged.
func (a *App) installedNeoForge() string {
	var m neoMarker
	b, err := os.ReadFile(a.markerPath())
	if err != nil || json.Unmarshal(b, &m) != nil || !neoReady(a.MinecraftDir, m.Version, a.markerPath()) {
		return ""
	}
	return m.Version
}

func explain(msg string, err error) error {
	var u *UserError
	if errors.As(err, &u) || errors.Is(err, context.Canceled) {
		return err
	}
	return &UserError{Msg: msg + " Finished downloads are kept, so trying again is quick.", Err: err}
}

func errNoLauncher() error {
	return &UserError{Msg: "The official Minecraft Launcher isn't installed. Install it, sign in once, then press Play here.",
		Label: "Get Minecraft Launcher", URL: DownloadURL}
}

// newerThan compares semantic versions such as 1.10.0 and 1.9.2, and treats
// pre-release suffixes (for example 1.5.2-rc1) as older than the final release.
func newerThan(a, b string) bool {
	parse := func(v string) (nums []int, pre string, ok bool) {
		core, suffix, _ := strings.Cut(v, "-")
		if core == "" {
			return nil, "", false
		}
		for _, p := range strings.Split(core, ".") {
			i, err := strconv.Atoi(p)
			if err != nil || i < 0 {
				return nil, "", false
			}
			nums = append(nums, i)
		}
		return nums, suffix, true
	}
	an, ap, aok := parse(a)
	bn, bp, bok := parse(b)
	if !aok || !bok {
		return false
	}
	if c := slices.Compare(an, bn); c != 0 {
		return c > 0
	}
	if ap == "" && bp != "" {
		return true
	}
	if ap != "" && bp == "" {
		return false
	}
	return comparePre(ap, bp) > 0
}

// comparePre compares pre-release identifiers segment by segment, comparing
// numeric suffixes numerically (so rc10 > rc2 and beta.10 > beta.2).
func comparePre(a, b string) int {
	ap, bp := strings.Split(a, "."), strings.Split(b, ".")
	for i := 0; i < len(ap) && i < len(bp); i++ {
		if ap[i] == bp[i] {
			continue
		}
		if ai, aerr := strconv.Atoi(ap[i]); aerr == nil {
			if bi, berr := strconv.Atoi(bp[i]); berr == nil {
				return cmp.Compare(ai, bi)
			}
		}
		aprefix, anum, aok := splitTrailingNum(ap[i])
		bprefix, bnum, bok := splitTrailingNum(bp[i])
		if aok && bok && aprefix == bprefix {
			return cmp.Compare(anum, bnum)
		}
		return strings.Compare(ap[i], bp[i])
	}
	return len(ap) - len(bp)
}

func splitTrailingNum(s string) (prefix string, num int, ok bool) {
	i := len(s)
	for i > 0 && s[i-1] >= '0' && s[i-1] <= '9' {
		i--
	}
	if i == 0 || i == len(s) {
		return s, 0, false
	}
	n, err := strconv.Atoi(s[i:])
	if err != nil {
		return s, 0, false
	}
	return s[:i], n, true
}

// NewerLauncher returns the latest released version if it isn't this one.
func NewerLauncher(ctx context.Context, current string) string {
	if IsBeta() {
		return latestBetaVersion(ctx, releasesAPIURL, TagPrefix(), current)
	}
	c := *client
	c.CheckRedirect = func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse }
	req, err := http.NewRequestWithContext(ctx, "HEAD", ReleasesURL, nil)
	if err != nil {
		return ""
	}
	req.Header.Set("User-Agent", userAgent)
	res, err := c.Do(req)
	if err != nil {
		return ""
	}
	res.Body.Close()
	_, v, ok := strings.Cut(res.Header.Get("Location"), "/tag/"+TagPrefix())
	if !ok || !versionRE.MatchString(v) || !newerThan(v, current) {
		return ""
	}
	return v
}
