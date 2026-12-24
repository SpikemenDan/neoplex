package core

import (
	"bufio"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"io/fs"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"sync/atomic"
)

const (
	neoMaven    = "https://maven.neoforged.net/releases/net/neoforged/neoforge/"
	javaIndex   = "https://piston-meta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json"
	javaRuntime = "java-runtime-delta" // Java 21, what Minecraft 1.21.1 uses
)

// neoMarker lists what our install put into .minecraft.
type neoMarker struct {
	Version string           `json:"version"`
	Files   map[string]int64 `json:"files"`
}

func neoReady(mcDir, version, markerPath string) bool {
	var m neoMarker
	b, err := os.ReadFile(markerPath)
	if err != nil || json.Unmarshal(b, &m) != nil || m.Version != version || len(m.Files) == 0 {
		return false
	}
	for rel, size := range m.Files {
		p, err := safeJoin(mcDir, rel)
		if err != nil {
			return false
		}
		if info, err := os.Stat(p); err != nil || info.Size() != size {
			return false
		}
	}
	return true
}

// runNeoInstaller runs the official installer with install, such as
// --install-client, against a temporary folder and returns that folder. That
// way a failed install leaves nothing behind.
func (a *App) runNeoInstaller(ctx context.Context, version, install string, report func(Progress)) (string, error) {
	java, err := a.findJava(ctx, report)
	if err != nil {
		return "", fmt.Errorf("getting Java: %w", err)
	}
	report(Progress{Step: "Downloading the NeoForge installer"})
	name := "neoforge-" + version + "-installer.jar"
	base := neoMaven + version + "/" + name
	sum, err := fetchBytes(ctx, base+".sha256")
	if err != nil {
		return "", err
	}
	stage := a.neoStage()
	os.RemoveAll(stage)
	jar := filepath.Join(stage, name)
	if err := download(ctx, base, jar, "sha256", strings.TrimSpace(string(sum)), nil); err != nil {
		return "", err
	}
	mc := filepath.Join(stage, "mc")
	if err := os.MkdirAll(mc, 0o755); err != nil {
		return "", err
	}
	if err := os.WriteFile(filepath.Join(mc, "launcher_profiles.json"), []byte(`{"profiles":{}}`), 0o644); err != nil {
		return "", err
	}
	report(Progress{Step: "Installing NeoForge " + version + " (about a minute)"})
	cmd := exec.CommandContext(ctx, java, "-jar", jar, install, mc)
	cmd.Dir = stage
	hideWindow(cmd)
	out, err := cmd.StdoutPipe()
	if err != nil {
		return "", err
	}
	cmd.Stderr = cmd.Stdout
	if err := cmd.Start(); err != nil {
		return "", err
	}
	var last string
	sc := bufio.NewScanner(out)
	sc.Buffer(nil, 1<<20)
	for sc.Scan() {
		if l := strings.TrimSpace(sc.Text()); l != "" {
			last = l
			a.Log("neoforge: %s", l)
		}
	}
	io.Copy(io.Discard, out)
	if err := cmd.Wait(); err != nil {
		return "", fmt.Errorf("the NeoForge installer failed: %s (%w)", last, err)
	}
	return mc, nil
}

func (a *App) neoStage() string { return filepath.Join(a.DataDir, "tmp-neoforge") }

// installNeoForge installs it for players and copies the result into
// .minecraft, so no second "NeoForge" profile shows up in the launcher.
func (a *App) installNeoForge(ctx context.Context, version string, verify bool, report func(Progress)) error {
	defer os.RemoveAll(a.neoStage())
	mc, err := a.runNeoInstaller(ctx, version, "--install-client", report)
	if err != nil {
		return err
	}
	id := "neoforge-" + version
	if _, err := os.Stat(filepath.Join(mc, "versions", id, id+".json")); err != nil {
		return fmt.Errorf("the NeoForge installer finished without installing")
	}
	report(Progress{Step: "Finishing NeoForge"})
	return a.copyNeoForge(mc, a.MinecraftDir, version, verify, "libraries", "versions")
}

// copyNeoForge copies folders of a finished install to dir and notes them down.
func (a *App) copyNeoForge(mc, dir, version string, verify bool, folders ...string) error {
	var before neoMarker
	if b, err := os.ReadFile(a.markerPath()); err == nil {
		_ = json.Unmarshal(b, &before)
	}
	m := neoMarker{Version: version, Files: map[string]int64{}}
	for _, top := range folders {
		root := filepath.Join(mc, top)
		err := filepath.WalkDir(root, func(p string, d fs.DirEntry, err error) error {
			if err != nil || d.IsDir() {
				return err
			}
			rel, err := filepath.Rel(mc, p)
			if err != nil {
				return err
			}
			info, err := d.Info()
			if err != nil {
				return err
			}
			dest := filepath.Join(dir, rel)
			m.Files[filepath.ToSlash(rel)] = info.Size()
			if have, err := os.Stat(dest); err == nil {
				if have.Size() == info.Size() && !verify {
					return nil
				}
				if _, ours := before.Files[filepath.ToSlash(rel)]; !ours && have.Size() != info.Size() {
					if err := setAside(dest); err != nil {
						return inUse(err)
					}
				}
			}
			if err := os.MkdirAll(filepath.Dir(dest), 0o755); err != nil {
				return err
			}
			if err := copyFile(p, dest); err != nil {
				return inUse(err)
			}
			return nil
		})
		if err != nil {
			return err
		}
	}
	b, _ := json.MarshalIndent(m, "", " ")
	return writeFileAtomic(a.markerPath(), b)
}

func copyFile(src, dest string) error {
	in, err := os.Open(src)
	if err != nil {
		return err
	}
	defer in.Close()
	tmp := dest + ".neoplex-tmp"
	out, err := os.Create(tmp)
	if err != nil {
		return err
	}
	_, err = io.Copy(out, in)
	if cerr := out.Close(); err == nil {
		err = cerr
	}
	if err == nil {
		err = os.Rename(tmp, dest)
	}
	if err != nil {
		os.Remove(tmp)
	}
	return err
}

func javaExe(home string) string {
	if runtime.GOOS == "windows" {
		return filepath.Join(home, "bin", "java.exe")
	}
	if runtime.GOOS == "darwin" {
		home = filepath.Join(home, "jre.bundle", "Contents", "Home")
	}
	return filepath.Join(home, "bin", "java")
}

func javaPlatform() string {
	switch runtime.GOOS + "/" + runtime.GOARCH {
	case "windows/arm64":
		return "windows-arm64"
	case "windows/386":
		return "windows-x86"
	case "darwin/arm64":
		return "mac-os-arm64"
	case "darwin/amd64":
		return "mac-os"
	case "linux/amd64":
		return "linux"
	}
	return "windows-x64"
}

// findJava uses the Java the Minecraft Launcher already downloaded, or gets
// the same one from Mojang. The player's own Java is left alone.
func (a *App) findJava(ctx context.Context, report func(Progress)) (string, error) {
	plat := javaPlatform()
	own := filepath.Join(a.DataDir, "java")
	roots := []string{""}
	if !a.ownJava {
		roots = append(launcherRuntimeDirs(a.MinecraftDir), "")
	}
	for _, root := range roots {
		home := filepath.Join(root, javaRuntime, plat, javaRuntime)
		if root == "" {
			home = own
		}
		exe := javaExe(home)
		if _, err := os.Stat(exe); err != nil {
			continue
		}
		cmd := exec.CommandContext(ctx, exe, "-version")
		hideWindow(cmd)
		if cmd.Run() == nil {
			a.Log("using Java at %s", exe)
			return exe, nil
		}
	}

	report(Progress{Step: "Downloading Java"})
	b, err := fetchBytes(ctx, javaIndex)
	if err != nil {
		return "", err
	}
	var all map[string]map[string][]struct {
		Manifest struct{ URL, SHA1 string } `json:"manifest"`
	}
	if err := json.Unmarshal(b, &all); err != nil {
		return "", err
	}
	builds := all[plat][javaRuntime]
	if len(builds) == 0 {
		return "", fmt.Errorf("Mojang has no Java for %s", plat)
	}
	b, err = fetchBytes(ctx, builds[0].Manifest.URL)
	if err != nil {
		return "", err
	}
	if sum, _ := hashBytes("sha1", b); !strings.EqualFold(sum, builds[0].Manifest.SHA1) {
		return "", fmt.Errorf("the Java file list arrived damaged")
	}
	type jfile struct {
		path       string
		Type       string `json:"type"`
		Executable bool   `json:"executable"`
		Target     string `json:"target"`
		Downloads  struct {
			Raw struct {
				URL, SHA1 string
				Size      int64
			} `json:"raw"`
		} `json:"downloads"`
	}
	var man struct{ Files map[string]jfile }
	if err := json.Unmarshal(b, &man); err != nil {
		return "", err
	}
	tmp := own + ".tmp"
	os.RemoveAll(tmp)
	var files []jfile
	var total int64
	for p, f := range man.Files {
		if f.Type == "file" {
			f.path = p
			files = append(files, f)
			total += f.Downloads.Raw.Size
		}
	}
	var done atomic.Int64
	err = parallel(ctx, 8, files, func(ctx context.Context, f jfile) error {
		dest, err := safeJoin(tmp, f.path)
		if err != nil {
			return err
		}
		if err := download(ctx, f.Downloads.Raw.URL, dest, "sha1", f.Downloads.Raw.SHA1, func(n int64) { done.Add(n) }); err != nil {
			return err
		}
		report(Progress{Step: fmt.Sprintf("Downloading Java (%d of %d MB)", done.Load()>>20, total>>20), Done: done.Load(), Total: total})
		if f.Executable {
			return os.Chmod(dest, 0o755)
		}
		return nil
	})
	if err != nil {
		return "", err
	}
	for p, f := range man.Files {
		if f.Type == "link" {
			dest, err := safeJoin(tmp, p)
			if err != nil {
				return "", err
			}
			if !filepath.IsLocal(filepath.Join(filepath.Dir(filepath.FromSlash(p)), filepath.FromSlash(f.Target))) {
				return "", fmt.Errorf("unsafe link in the Java download")
			}
			os.MkdirAll(filepath.Dir(dest), 0o755)
			if err := os.Symlink(f.Target, dest); err != nil {
				return "", err
			}
		}
	}
	os.RemoveAll(own)
	if err := os.Rename(tmp, own); err != nil {
		return "", err
	}
	return javaExe(own), nil
}
