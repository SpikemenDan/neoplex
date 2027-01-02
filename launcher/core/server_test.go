package core

import (
	"context"
	"fmt"
	"net"
	"os"
	"path/filepath"
	"runtime"
	"slices"
	"strings"
	"testing"
	"time"
)

// publishServer writes a server pack with plain files.
func (f *fakePack) publishServer(version string, files map[string]string) {
	idx := "hash-format = \"sha256\"\n"
	for name, body := range files {
		f.files["/pack/"+name] = body
		idx += fmt.Sprintf("[[files]]\nfile = %q\nhash = %q\n", name, sum(body))
	}
	f.files["/pack/index.toml"] = idx
	f.files["/pack/pack.toml"] = fmt.Sprintf("version = %q\n[index]\nfile = \"index.toml\"\nhash-format = \"sha256\"\nhash = %q\n[versions]\nminecraft = \"1.21.1\"\nneoforge = \"21.1.268\"\n", version, sum(idx))
}

// An update has to bring new mods and configs without touching the world,
// the settings players voted on, or anything the host changed.
func TestServerUpdateKeepsWhatIsTheirs(t *testing.T) {
	f := newFakePack(t)
	dir, data := t.TempDir(), t.TempDir()
	game := filepath.Join(dir, "server")
	write := func(rel, body string) {
		p := filepath.Join(game, filepath.FromSlash(rel))
		os.MkdirAll(filepath.Dir(p), 0o755)
		if err := os.WriteFile(p, []byte(body), 0o644); err != nil {
			t.Fatal(err)
		}
	}
	read := func(rel string) string {
		b, err := os.ReadFile(filepath.Join(game, filepath.FromSlash(rel)))
		if err != nil {
			return "missing"
		}
		return string(b)
	}
	update := func(verify bool) {
		t.Helper()
		p, err := FetchPack(context.Background(), f.URL+"/pack/pack.toml", filepath.Join(data, "cache"))
		if err == nil {
			err = checkServerPack(p)
		}
		if err == nil {
			_, err = Sync(context.Background(), p, nil, game, filepath.Join(game, serverState), filepath.Join(data, "tmp"), verify, func(Progress) {})
		}
		if err != nil {
			t.Fatal(err)
		}
	}
	f.publishServer("1", map[string]string{"mods/a.jar": "a1", "mods/gone.jar": "x",
		"config/same.toml": "same", "config/twin.toml": "same", "config/new.toml": "v1", "config/edited.toml": "v1", "config/dropped.toml": "v1"})
	update(false)
	theirs := map[string]string{
		"world/level.dat": "world", "world/region/r.0.0.mca": "land", "server.properties": "motd=mine", "eula.txt": "eula=true",
		"config/neoplexcore-server.toml": "voted", "config/other-mod.toml": "made by a mod", "mods/hosts-own.jar": "own", "whitelist.json": "[]",
		"config/same.toml": "same, but the mod added comments",
	}
	for rel, body := range theirs {
		write(rel, body)
	}
	write("config/edited.toml", "changed by the host")
	write("config/dropped.toml", "changed by the host")
	for _, verify := range []bool{false, true} {
		update(verify) // nothing new, so nothing changes
		if read("config/edited.toml") != "changed by the host" || read("config/same.toml") != theirs["config/same.toml"] {
			t.Fatalf("verify=%v overwrote a config that the pack didn't change", verify)
		}
	}
	f.publishServer("2", map[string]string{"mods/a.jar": "a2", "config/same.toml": "same", "config/twin.toml": "same", "config/new.toml": "v2", "config/edited.toml": "v2",
		"moonlight-global-datapacks/neoplex-overrides/data/lootr/a.json": "{}"})
	update(false)
	for rel, body := range theirs {
		if read(rel) != body {
			t.Errorf("%s became %q", rel, read(rel))
		}
	}
	for rel, body := range map[string]string{"mods/a.jar": "a2", "mods/gone.jar": "missing", "config/new.toml": "v2", "config/new.toml.old1": "missing", "moonlight-global-datapacks/neoplex-overrides/data/lootr/a.json": "{}", "config/twin.toml": "same",
		"config/edited.toml": "v2", "config/edited.toml.old1": "changed by the host",
		"config/dropped.toml": "missing", "config/dropped.toml.old1": "changed by the host"} {
		if read(rel) != body {
			t.Errorf("%s is %q, not %q", rel, read(rel), body)
		}
	}
}

func TestServerPackMayNotTouch(t *testing.T) {
	for _, p := range []string{"world/level.dat", "server.properties", "eula.txt", "ops.json", "config/neoplexcore-server.toml",
		"config/NeoplexCore-server.toml", "config/../server.properties", "Server-Icon.png", "icons/server-icon.png", "mods/../world/level.dat", "run.bat",
		"moonlight-global-datapacks/hosts-own/pack.mcmeta", "moonlight-global-datapacks/neoplex-overrides/../../server.properties"} {
		if checkServerPack(&Pack{Files: []PackFile{{Path: p}}}) == nil {
			t.Errorf("%s was allowed", p)
		}
	}
	if err := checkServerPack(&Pack{Files: []PackFile{{Path: "mods/a.jar"}, {Path: "config/ftbquests/quests/data.snbt"},
		{Path: "moonlight-global-datapacks/neoplex-overrides/pack.mcmeta"}, {Path: "server-icon.png"}}}); err != nil {
		t.Error(err)
	}
}

func TestSuggestServerMemory(t *testing.T) {
	for total, want := range map[int]int{0: 8192, 8000: 4096, 16000: 6144, 32300: 12288, 65000: 12288} {
		if got := SuggestServerMemory(total); got != want {
			t.Errorf("%d MB: got %d, want %d", total, got, want)
		}
	}
}

func TestEULAAndProperties(t *testing.T) {
	s := &Server{Settings: ServerSettings{Dir: t.TempDir()}, app: &App{}}
	if s.EULAAccepted() || s.port() != 25565 {
		t.Fatal("an empty folder has nothing accepted")
	}
	os.WriteFile(filepath.Join(s.Dir(), "eula.txt"), []byte("#x\neula=false\n"), 0o644)
	if s.EULAAccepted() {
		t.Fatal("eula=false counted as accepted")
	}
	if s.AcceptEULA(); !s.EULAAccepted() {
		t.Fatal("accepting did nothing")
	}
	s.firstProperties()
	b, _ := os.ReadFile(s.propertiesPath())
	for _, l := range []string{"online-mode=false", "white-list=true", "allow-flight=true", "view-distance=8", "simulation-distance=6"} {
		if !slices.Contains(strings.Split(string(b), "\n"), l) {
			t.Errorf("a new server.properties lacks %s", l)
		}
	}
	os.WriteFile(s.propertiesPath(), []byte("server-port = 25570\r\n"), 0o644)
	s.firstProperties()
	if s.port() != 25570 {
		t.Fatal("server.properties was replaced")
	}
}

func TestMixAuthSafetyAndServerSideMods(t *testing.T) {
	s := &Server{Settings: ServerSettings{Dir: t.TempDir()}, app: &App{}}
	os.MkdirAll(filepath.Join(s.Dir(), "mods"), 0o755)
	os.WriteFile(s.propertiesPath(), []byte("online-mode=false\n"), 0o644)
	if err := s.checkAuthSafety(); err == nil {
		t.Fatal("offline-mode server without MixAuth must fail checkAuthSafety")
	}
	os.WriteFile(filepath.Join(s.Dir(), "mods", "mixauth-1.21.1-1.4.0.jar"), []byte("jar"), 0o644)
	if err := s.checkAuthSafety(); err != nil {
		t.Fatalf("offline-mode server with MixAuth should pass: %v", err)
	}
	os.Remove(filepath.Join(s.Dir(), "mods", "mixauth-1.21.1-1.4.0.jar"))
	os.WriteFile(s.propertiesPath(), []byte("online-mode=true\n"), 0o644)
	if err := s.checkAuthSafety(); err != nil {
		t.Fatalf("online-mode server without MixAuth should pass: %v", err)
	}

	// Server pack fetch must keep side="server" mods (player fetch skips them).
	f := newFakePack(t)
	body := "server-mod"
	meta := fmt.Sprintf("name = \"mixauth\"\nfilename = \"mixauth.jar\"\nside = \"server\"\n[download]\nurl = %q\nhash-format = \"sha256\"\nhash = %q\n",
		f.URL+"/jars/mixauth.jar", sum(body))
	idx := fmt.Sprintf("hash-format = \"sha256\"\n[[files]]\nfile = \"mods/mixauth.pw.toml\"\nhash = %q\nmetafile = true\n", sum(meta))
	f.files["/jars/mixauth.jar"] = body
	f.files["/pack/mods/mixauth.pw.toml"] = meta
	f.files["/pack/index.toml"] = idx
	f.files["/pack/pack.toml"] = fmt.Sprintf("name = \"T\"\nversion = \"1\"\n[index]\nfile = \"index.toml\"\nhash-format = \"sha256\"\nhash = %q\n[versions]\nminecraft = \"1.21.1\"\nneoforge = \"21.1.268\"\n", sum(idx))
	cache := filepath.Join(t.TempDir(), "cache")
	if p, err := FetchPack(context.Background(), f.URL+"/pack/pack.toml", cache); err != nil || len(p.Files) != 0 {
		t.Fatalf("player FetchPack should skip side=server: %v, files=%d", err, len(p.Files))
	}
	if p, err := FetchServerPack(context.Background(), f.URL+"/pack/pack.toml", cache); err != nil || len(p.Files) != 1 || p.Files[0].Path != "mods/mixauth.jar" {
		t.Fatalf("FetchServerPack should keep side=server: %v, files=%+v", err, p.Files)
	}
}

// A shell script stands in for the server.
func TestProcess(t *testing.T) {
	if runtime.GOOS == "windows" {
		t.Skip("needs a shell")
	}
	script := filepath.Join(t.TempDir(), "server")
	os.WriteFile(script, []byte(`#!/bin/sh
echo "[main/INFO]: Loading"
echo '[Server thread/INFO] [minecraft/DedicatedServer]: Done (1.5s)! For help, type "help"'
while read -r l; do echo "got $l"; [ "$l" = stop ] && exit 0; [ "$l" = crash ] && exit 1
[ "$l" = "/stop in the game" ] && exit 0
[ "$l" = oops ] && echo '[Server thread/ERROR]: Encountered an unexpected exception' && exit 0; done
`), 0o755)
	p := &Process{log: t.Logf}
	until := func(ph ServerPhase) {
		t.Helper()
		for range 200 {
			if p.Status().Phase == ph {
				return
			}
			time.Sleep(20 * time.Millisecond)
		}
		t.Fatalf("still in phase %d, not %d", p.Status().Phase, ph)
	}
	for _, how := range []string{"stop", "crash", "//stop in the game", "oops"} {
		if err := p.start("/bin/sh", t.TempDir(), 1, script); err != nil {
			t.Fatal(err)
		}
		until(Running)
		if err := p.start("/bin/sh", t.TempDir(), 1, script); err == nil {
			t.Fatal("started twice")
		}
		p.Send("/say hi")
		p.Send(how)
		p.Wait()
		until(Stopped)
		if got := p.Status().Crashed; got != (how == "crash" || how == "oops") {
			t.Errorf("%s: crashed is %v", how, got)
		}
		if all := strings.Join(p.Lines(100), "\n"); !strings.Contains(all, "got say hi") {
			t.Errorf("console: %s", all)
		}
	}
	if p.Send("hi") == nil {
		t.Error("sent a command to a stopped server")
	}
}

// Chat is in the console too, so it must not be able to end the server.
func TestFailedToStart(t *testing.T) {
	if runtime.GOOS == "windows" {
		t.Skip("needs a shell")
	}
	defer func(d time.Duration) { hangAfter = d }(hangAfter)
	hangAfter = 200 * time.Millisecond
	const failed = "echo '[Server thread/INFO]: Failed to start the minecraft server'\n"
	run := func(script string, stop bool) (*Process, time.Duration) {
		f := filepath.Join(t.TempDir(), "server")
		os.WriteFile(f, []byte("#!/bin/sh\n"+script), 0o755)
		p := &Process{log: t.Logf}
		if err := p.start("/bin/sh", t.TempDir(), 1, f); err != nil {
			t.Fatal(err)
		}
		for stop && p.Status().Phase != Running {
			time.Sleep(10 * time.Millisecond)
		}
		begin := time.Now()
		if stop {
			p.Stop()
		}
		p.Wait()
		return p, time.Since(begin)
	}
	if p, took := run(failed+"exec sleep 20\n", false); !p.Status().Crashed || took > 10*time.Second {
		t.Errorf("a server that hangs: crashed is %v after %s", p.Status().Crashed, took)
	}
	p, _ := run("echo '[Server thread/INFO]: Done (1.5s)! For help'\nread -r l\n"+failed+"sleep 1\necho saved\n", true)
	if l := p.Lines(1); p.Status().Crashed || len(l) != 1 || l[0] != "saved" {
		t.Errorf("killed while saving: %q", l)
	}
}

func TestConsumeUpdateRestart(t *testing.T) {
	dir := t.TempDir()
	s := &Server{Settings: ServerSettings{Dir: dir}, app: &App{DataDir: dir}}
	if s.ConsumeUpdateRestart() {
		t.Fatal("expected false when marker is absent")
	}
	marker := filepath.Join(dir, UpdateRestartMarker)
	if err := os.WriteFile(marker, []byte("requestedBy=SpikemenDan\n"), 0o644); err != nil {
		t.Fatal(err)
	}
	if !s.ConsumeUpdateRestart() {
		t.Fatal("expected true when marker exists")
	}
	if _, err := os.Stat(marker); !os.IsNotExist(err) {
		t.Fatalf("marker should be removed after consuming, err=%v", err)
	}
	if s.ConsumeUpdateRestart() {
		t.Fatal("expected false on second consume")
	}
}

func TestPortInUse(t *testing.T) {
	l, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	port := l.Addr().(*net.TCPAddr).Port
	if !portInUse(port) {
		t.Error("missed a listening server")
	}
	l.Close()
	if portInUse(port) {
		t.Error("saw a server that's gone")
	}
}

// TestServerLive installs the real server, starts it, updates it with a world
// in place and checks that nothing of the host's changed. It needs
// NEOPLEX_SERVER_PACK_URL and NEOPLEX_LIVE.
func TestServerLive(t *testing.T) {
	if os.Getenv("NEOPLEX_LIVE") == "" || os.Getenv("NEOPLEX_SERVER_PACK_URL") == "" {
		t.Skip("set NEOPLEX_LIVE and NEOPLEX_SERVER_PACK_URL")
	}
	defer func() { allowHTTP = false }()
	root := os.Getenv("NEOPLEX_LIVE_DIR")
	if root == "" {
		root = t.TempDir()
	}
	for _, e := range []string{"HOME", "USERPROFILE"} {
		t.Setenv(e, root)
	}
	for _, e := range []string{"APPDATA", "XDG_CONFIG_HOME"} {
		t.Setenv(e, filepath.Join(root, "appdata"))
	}
	s, err := NewServer()
	if err != nil {
		t.Fatal(err)
	}
	s.Settings.MemoryMB = 5120
	t.Cleanup(func() { s.Stop(); s.Kill(); s.Wait() })
	step := ""
	report := func(p Progress) {
		if w, _, _ := strings.Cut(p.Step, ":"); w != step && !strings.HasPrefix(p.Step, "Downloading Java (") {
			step = w
			t.Log(p.Step)
		}
	}
	ctx := context.Background()
	run := func() {
		t.Helper()
		began := time.Now()
		if err := s.Run(ctx); err != nil {
			t.Fatal(err)
		}
		for i := 0; s.Status().Phase == Starting && i < 600; i++ {
			time.Sleep(time.Second)
		}
		if st := s.Status(); st.Phase != Running {
			t.Fatalf("didn't start: %+v\n%s", st, strings.Join(s.Lines(60), "\n"))
		}
		t.Logf("running after %s", time.Since(began).Round(time.Second))
		for i := 0; s.Status().Max == 0 && i < 30; i++ {
			time.Sleep(time.Second)
		}
		if s.Status().Max != 50 {
			t.Errorf("status answer: %+v", s.Status())
		}
		s.Stop()
		s.Wait()
		if s.Status().Crashed {
			t.Error("stopping counted as a crash")
		}
	}
	if _, err := s.Prepare(ctx, false, report); err != nil {
		t.Fatal(err)
	}
	if !s.EULAAccepted() && s.Run(ctx) == nil {
		t.Fatal("ran without the EULA")
	}
	if err := s.AcceptEULA(); err != nil {
		t.Fatal(err)
	}
	run()
	before := hashTree(t, s.Dir(), "world", "config", "server.properties", "eula.txt")
	if before["world/level.dat"] == "" || before["config/neoplexcore-server.toml"] == "" {
		t.Fatal("the server didn't write its world and settings")
	}
	for _, verify := range []bool{false, true} {
		if _, err := s.Prepare(ctx, verify, report); err != nil {
			t.Fatal(err)
		}
	}
	after := hashTree(t, s.Dir(), "world", "config", "server.properties", "eula.txt")
	for p, h := range before {
		if after[p] != h {
			t.Errorf("an update changed %s", p)
		}
	}
	t.Logf("%d of the server's files are unchanged after an update and a repair", len(before))
	run()
}

func hashTree(t *testing.T, root string, tops ...string) map[string]string {
	m := map[string]string{}
	for _, top := range tops {
		err := filepath.WalkDir(filepath.Join(root, top), func(p string, d os.DirEntry, err error) error {
			if err != nil || d.IsDir() {
				return err
			}
			rel, _ := filepath.Rel(root, p)
			m[filepath.ToSlash(rel)], err = hashFile("sha256", p)
			return err
		})
		if err != nil {
			t.Fatal(err)
		}
	}
	return m
}

func TestHold(t *testing.T) {
	p := &Process{}
	p.Hold(true)
	if p.Status().Phase != Starting {
		t.Fatal("not held")
	}
	p.Leave()
	if st := p.Status(); st.Phase != Stopped || st.Crashed {
		t.Errorf("stopped by the host: %+v", st)
	}
	p.Hold(true)
	p.Hold(false)
	if !p.Status().Crashed {
		t.Error("a failed start has to show")
	}
}
