package core

import (
	"context"
	"encoding/json"
	"fmt"
	"net"
	"os"
	"path"
	"path/filepath"
	"runtime"
	"slices"
	"strconv"
	"strings"
	"time"
)

const (
	DefaultServerPackURL = "https://raw.githubusercontent.com/SpikemenDan/neoplex/main/pack/packwiz-server/pack.toml"
	EULAURL              = "https://aka.ms/MinecraftEULA"

	serverFolder = "Neoplex Server"
	serverState  = "neoplex-server.json" // like stateName, so neither app takes the other's folder for its own

	// StartArg starts the server as soon as the app opens.
	StartArg = "--start"

	MinServerMB, MaxServerMB = 4096, 16384 // more than 16 GB only makes Java's pauses longer
)

// ServerSettings are the host's choices.
type ServerSettings struct {
	Dir        string `json:"dir,omitempty"`        // "" until the host confirms one
	MemoryMB   int    `json:"memoryMB"`
	PackBranch string `json:"packBranch,omitempty"` // beta channel only; "" uses default branch
}

// Server installs, updates and runs the Neoplex server. Nothing outside
// DataDir and Dir is touched, apart from the entry that opens the app when
// the PC turns on.
type Server struct {
	Settings ServerSettings
	Process
	app *App
	own *owner // held while this copy of the app is the one in charge
}

func NewServer() (*Server, error) {
	cfg, err := os.UserConfigDir()
	if err != nil {
		return nil, err
	}
	a := &App{DataDir: filepath.Join(cfg, ServerFolderName()), PackURL: DefaultServerPackURLForChannel(), ownJava: true}
	if v := os.Getenv("NEOPLEX_SERVER_PACK_URL"); v != "" {
		a.PackURL = v
		allowHTTP = strings.HasPrefix(v, "http://127.0.0.1:") // a pack on this PC, for testing
	}
	if err := os.MkdirAll(a.DataDir, 0o755); err != nil {
		return nil, err
	}
	a.openLog()
	s := &Server{app: a}
	s.log = a.Log
	if b, err := os.ReadFile(a.settingsPath()); err == nil {
		_ = json.Unmarshal(b, &s.Settings)
	}
	if m := s.Settings.MemoryMB; m < MinServerMB || m > MaxServerMB {
		s.Settings.MemoryMB = SuggestServerMemory(totalMemoryMB())
	}
	if IsBeta() && os.Getenv("NEOPLEX_SERVER_PACK_URL") == "" {
		a.PackURL = ServerPackURLForBranch(s.PackBranch())
	}
	return s, nil
}

// SuggestServerMemory takes three eighths of the PC's memory: 12 GB of 32.
// The rest is for Java's own needs, the system and backups.
func SuggestServerMemory(totalMB int) int {
	if totalMB <= 0 {
		return 8192
	}
	gb := (totalMB*3/8 + 512) / 1024
	return min(max(gb*1024, MinServerMB), 12288)
}

func (s *Server) Log(format string, v ...any) { s.app.Log(format, v...) }
func (s *Server) LogPath() string             { return s.app.LogPath() }
func (s *Server) statePath() string           { return filepath.Join(s.Dir(), serverStateFileName()) }

func (s *Server) SaveSettings() error {
	b, _ := json.MarshalIndent(s.Settings, "", "  ")
	return writeFileAtomic(s.app.settingsPath(), b)
}

// UpdateSelf is App.UpdateSelf.
func (s *Server) UpdateSelf(ctx context.Context, v string) error { return s.app.UpdateSelf(ctx, v) }

// Dir is the server folder, with the world in it. The suggested place is not
// in Documents or on the desktop, because OneDrive often copies those while
// the server is writing to them.
func (s *Server) Dir() string {
	if s.Settings.Dir != "" {
		return longPath(s.Settings.Dir)
	}
	home, err := os.UserHomeDir()
	if err != nil {
		return filepath.Join(s.app.DataDir, ServerFolderName())
	}
	return longPath(filepath.Join(home, ServerFolderName()))
}

// SetDir checks a folder and saves it. A folder with other files in it gets a
// new folder inside, unless exact is set.
func (s *Server) SetDir(dir string, exact bool) error {
	dir = filepath.Clean(dir)
	err := checkDir(dir, serverStateFileName())
	if err != nil && !exact {
		dir, err = suggestDir(dir, ServerFolderName(), serverStateFileName())
	}
	if err != nil {
		return err
	}
	s.Settings.Dir = dir
	return s.SaveSettings()
}

// PackBranch returns the active server pack branch.
func (s *Server) PackBranch() string {
	if IsBeta() && ValidBranch(s.Settings.PackBranch) {
		return s.Settings.PackBranch
	}
	return PackBranch()
}

// SetPackBranch switches the beta server app's pack branch and persists it.
func (s *Server) SetPackBranch(branch string) error {
	if !IsBeta() {
		return nil
	}
	if !ValidBranch(branch) {
		branch = PackBranch()
	}
	s.Settings.PackBranch = branch
	if os.Getenv("NEOPLEX_SERVER_PACK_URL") == "" {
		s.app.PackURL = ServerPackURLForBranch(branch)
	}
	return s.SaveSettings()
}

// InstalledVersion is the pack version on disk, "" before the first install.
func (s *Server) InstalledVersion() string { return loadState(s.statePath()).Version }

func (s *Server) FetchPack(ctx context.Context) (*Pack, error) {
	return FetchServerPack(ctx, s.app.PackURL, s.app.cacheDir())
}

// checkServerPack refuses a pack that would touch anything the server or its
// players own: the world, server.properties, the EULA, or the settings that
// players vote on. Those files are never written or deleted by an update.
func checkServerPack(p *Pack) error {
	for i := range p.Files {
		f := &p.Files[i]
		low := strings.ToLower(f.Path)
		switch {
		case path.Clean(f.Path) != f.Path: // such as config/../server.properties
			return fmt.Errorf("odd path in the pack: %s", f.Path)
		case strings.HasPrefix(low, "mods/"):
		case strings.HasPrefix(low, "config/") && !strings.HasPrefix(low, "config/neoplexcore"),
			strings.HasPrefix(low, "moonlight-global-datapacks/neoplex-"), // our datapacks for every world
			f.Path == "server-icon.png":                                   // the logo in the multiplayer list
			f.Config = true
		default:
			return fmt.Errorf("the pack wants to change %s, which updates may not touch", f.Path)
		}
	}
	return nil
}

// Prepare installs or updates everything the server needs. The returned note
// is non-empty when the update check failed but an older install is fine.
func (s *Server) Prepare(ctx context.Context, verify bool, report func(Progress)) (note string, err error) {
	a, dir := s.app, s.Dir()
	defer func() {
		if err != nil {
			a.Log("failed: %v", err)
		}
	}()
	if err := checkDir(dir, serverStateFileName()); err != nil {
		return "", err
	}
	// Two servers on one folder would damage the world, and Windows can't
	// replace mods that are in use.
	if portInUse(s.port()) {
		return "", errAlreadyRunning(s.port())
	}
	report(Progress{Step: "Checking for updates"})
	packCtx, packCancel := ctx, func() {}
	if !verify && s.InstalledVersion() != "" && s.neoForge() != "" {
		packCtx, packCancel = context.WithTimeout(ctx, checkFor)
	}
	pack, err := s.FetchPack(packCtx)
	packCancel()
	if err == nil {
		err = checkServerPack(pack)
	}
	if err != nil {
		if ctx.Err() != nil {
			return "", ctx.Err()
		}
		a.Log("update check failed: %v", err)
		if v := s.InstalledVersion(); v != "" && s.neoForge() != "" && !verify {
			return "Couldn't check for updates, so this is still version " + v + ".", nil
		}
		return "", &UserError{Msg: "Couldn't reach the Neoplex pack. Check your internet connection and try again.", Err: err}
	}
	a.Log("server pack %s, neoforge %s, memory %d", pack.Version, pack.NeoForge, s.Settings.MemoryMB)

	res, err := Sync(ctx, pack, nil, dir, s.statePath(), filepath.Join(a.DataDir, "tmp-mods"), verify, report)
	if err != nil {
		return "", explain("The mods couldn't be updated.", err)
	}
	a.Log("mods and configs: %d written, %d removed", res.Downloaded, res.Removed)
	if verify || !neoReady(dir, pack.NeoForge, a.markerPath()) {
		if err := s.installNeoForge(ctx, pack.NeoForge, verify, report); err != nil {
			return "", explain("NeoForge couldn't be installed.", err)
		}
	}
	return "", s.firstProperties()
}

func (s *Server) installNeoForge(ctx context.Context, version string, verify bool, report func(Progress)) error {
	a := s.app
	defer os.RemoveAll(a.neoStage())
	mc, err := a.runNeoInstaller(ctx, version, "--install-server", report)
	if err != nil {
		return err
	}
	if _, err := os.Stat(filepath.Join(mc, filepath.FromSlash(argsFile(version)))); err != nil {
		return fmt.Errorf("the NeoForge installer finished without installing")
	}
	report(Progress{Step: "Finishing NeoForge"})
	return a.copyNeoForge(mc, s.Dir(), version, verify, "libraries")
}

// neoForge is the installed version, "" if it's missing or damaged.
func (s *Server) neoForge() string {
	var m neoMarker
	b, err := os.ReadFile(s.app.markerPath())
	if err != nil || json.Unmarshal(b, &m) != nil || !neoReady(s.Dir(), m.Version, s.app.markerPath()) {
		return ""
	}
	return m.Version
}

// argsFile is where NeoForge lists what to start Java with.
func argsFile(version string) string {
	name := "unix_args.txt"
	if runtime.GOOS == "windows" {
		name = "win_args.txt"
	}
	return "libraries/net/neoforged/neoforge/" + version + "/" + name
}

// firstProperties are the settings a new server starts with. Minecraft adds
// the rest. A file that's already there is left alone.
func (s *Server) firstProperties() error {
	p := s.propertiesPath()
	if _, err := os.Lstat(p); !os.IsNotExist(err) {
		return err
	}
	// MixAuth checks who players are, so Minecraft's own check is off.
	// The whitelist then decides who gets in, so it's on from the first start.
	// Without allow-flight, riding an airship counts as cheating.
	motd := "Neoplex Season 2"
	if IsBeta() {
		motd = "Neoplex Beta"
	}
	return writeFileAtomic(p, []byte(`motd=`+motd+`
online-mode=false
white-list=true
allow-flight=true
max-players=50
view-distance=8
simulation-distance=6
`))
}

func (s *Server) propertiesPath() string { return filepath.Join(s.Dir(), "server.properties") }

// port is the one in server.properties.
func (s *Server) port() int {
	b, _ := os.ReadFile(s.propertiesPath())
	for _, l := range strings.Split(string(b), "\n") {
		if k, v, ok := strings.Cut(strings.TrimSpace(l), "="); ok && strings.TrimSpace(k) == "server-port" {
			if n, err := strconv.Atoi(strings.TrimSpace(v)); err == nil && n > 0 && n < 65536 {
				return n
			}
		}
	}
	return 25565
}

func portInUse(port int) bool {
	c, err := net.DialTimeout("tcp", fmt.Sprintf("127.0.0.1:%d", port), time.Second)
	if err != nil {
		return false
	}
	c.Close()
	return true
}

func errAlreadyRunning(port int) error {
	return &UserError{Msg: fmt.Sprintf("A server is already running on this PC (port %d). Close it first. If you can't find it, restart the PC.", port)}
}

// EULAAccepted reports whether the host has agreed to Minecraft's terms.
func (s *Server) EULAAccepted() bool {
	b, err := os.ReadFile(filepath.Join(s.Dir(), "eula.txt"))
	return err == nil && slices.ContainsFunc(strings.Split(string(b), "\n"), func(l string) bool {
		return strings.EqualFold(strings.ReplaceAll(strings.TrimSpace(l), " ", ""), "eula=true")
	})
}

// AcceptEULA is only called when the host presses the button that says so.
func (s *Server) AcceptEULA() error {
	return writeFileAtomic(filepath.Join(s.Dir(), "eula.txt"),
		[]byte("# Accepted by the host in the "+ServerTitle()+" app. "+EULAURL+"\neula=true\n"))
}

// offlineMode reports whether server.properties explicitly sets online-mode=false.
func (s *Server) offlineMode() bool {
	b, _ := os.ReadFile(s.propertiesPath())
	for _, l := range strings.Split(string(b), "\n") {
		if k, v, ok := strings.Cut(strings.TrimSpace(l), "="); ok && strings.TrimSpace(k) == "online-mode" {
			return strings.EqualFold(strings.TrimSpace(v), "false")
		}
	}
	return false
}

// hasMixAuth reports whether a MixAuth JAR is installed in the server's mods folder.
func (s *Server) hasMixAuth() bool {
	entries, err := os.ReadDir(filepath.Join(s.Dir(), "mods"))
	if err != nil {
		return false
	}
	for _, e := range entries {
		name := strings.ToLower(e.Name())
		if !e.IsDir() && strings.HasPrefix(name, "mixauth") && strings.HasSuffix(name, ".jar") {
			return true
		}
	}
	return false
}

// checkAuthSafety refuses to launch an offline-mode server without MixAuth.
func (s *Server) checkAuthSafety() error {
	if s.offlineMode() && !s.hasMixAuth() {
		return &UserError{Msg: "MixAuth is missing from mods/, so starting with online-mode=false would allow anyone to impersonate whitelisted players. Press Repair or turn online-mode=true in server.properties."}
	}
	return nil
}

// Run starts the server. Prepare has to come first.
func (s *Server) Run(ctx context.Context) error {
	version := s.neoForge()
	if version == "" {
		return &UserError{Msg: "NeoForge is missing or damaged. Press Repair."}
	}
	if !s.EULAAccepted() {
		return &UserError{Msg: "Minecraft's EULA has to be accepted first."}
	}
	if err := s.checkAuthSafety(); err != nil {
		return err
	}
	java, err := s.app.findJava(ctx, func(Progress) {})
	if err != nil {
		return explain("Java couldn't be downloaded.", err)
	}
	if portInUse(s.port()) {
		return errAlreadyRunning(s.port())
	}
	mem := strconv.Itoa(s.Settings.MemoryMB)
	return s.Process.start(java, s.Dir(), s.port(), "-Xms"+mem+"M", "-Xmx"+mem+"M",
		"-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "@"+argsFile(version), "nogui")
}
