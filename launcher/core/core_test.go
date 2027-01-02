package core

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"sync/atomic"
	"testing"
	"time"
)

type fakePack struct {
	*httptest.Server
	files map[string]string
	hits  map[string]int
}

func newFakePack(t *testing.T) *fakePack {
	allowHTTP = true
	f := &fakePack{files: map[string]string{}, hits: map[string]int{}}
	f.Server = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		b, ok := f.files[r.URL.Path]
		if !ok {
			w.WriteHeader(404)
			return
		}
		fmt.Fprint(w, b)
	}))
	t.Cleanup(func() { f.Close(); allowHTTP = false })
	return f
}

func sum(s string) string { h, _ := hashBytes("sha256", []byte(s)); return h }

type entry struct{ name, body, option string }

// publish writes a pack with these mods plus a preserved options.txt.
func (f *fakePack) publish(version string, mods ...entry) {
	idx := "hash-format = \"sha256\"\n"
	for _, m := range mods {
		f.files["/jars/"+m.name] = m.body
		meta := fmt.Sprintf("name = %q\nfilename = %q\nside = \"client\"\n[download]\nurl = %q\nhash-format = \"sha256\"\nhash = %q\n",
			m.name, m.name, f.URL+"/jars/"+m.name, sum(m.body))
		if m.option != "" {
			meta += fmt.Sprintf("[option]\noptional = true\ndescription = %q\n", m.option)
		}
		f.files["/pack/mods/"+m.name+".pw.toml"] = meta
		idx += fmt.Sprintf("[[files]]\nfile = %q\nhash = %q\nmetafile = true\n", "mods/"+m.name+".pw.toml", sum(meta))
	}
	f.files["/pack/options.txt"] = "zoom:c"
	idx += fmt.Sprintf("[[files]]\nfile = \"options.txt\"\nhash = %q\npreserve = true\n", sum("zoom:c"))
	f.files["/pack/index.toml"] = idx
	f.files["/pack/pack.toml"] = fmt.Sprintf("name = \"T\"\nversion = %q\n[index]\nfile = \"index.toml\"\nhash-format = \"sha256\"\nhash = %q\n[versions]\nminecraft = \"1.21.1\"\nneoforge = \"21.1.268\"\n", version, sum(idx))
}

func quiet(Progress) {}

func TestSync(t *testing.T) {
	f := newFakePack(t)
	dir := t.TempDir()
	game := filepath.Join(dir, "game")
	st := filepath.Join(dir, "installed.json")
	sync := func(optional []string, verify bool) SyncResult {
		t.Helper()
		p, err := FetchPack(context.Background(), f.URL+"/pack/pack.toml", filepath.Join(dir, "cache"))
		if err != nil {
			t.Fatal(err)
		}
		r, err := Sync(context.Background(), p, optional, game, st, filepath.Join(dir, "tmp"), verify, quiet)
		if err != nil {
			t.Fatal(err)
		}
		return r
	}
	has := func(rel, want string) {
		t.Helper()
		b, err := os.ReadFile(filepath.Join(game, rel))
		if want == "" && err == nil {
			t.Fatalf("%s should be gone", rel)
		}
		if want != "" && string(b) != want {
			t.Fatalf("%s = %q, want %q", rel, b, want)
		}
	}
	far, vox := "Far Hills: far.", "Big Set (A + B): far."
	f.publish("1", entry{"a.jar", "a1", ""}, entry{"b.jar", "b1", ""}, entry{"dh.jar", "dh", far}, entry{"v1.jar", "v1", vox}, entry{"v2.jar", "v2", vox})

	if r := sync(nil, false); r.Downloaded != 3 {
		t.Fatalf("first install downloaded %d", r.Downloaded)
	}
	has("mods/dh.jar", "")
	if r := sync(nil, false); r != (SyncResult{}) {
		t.Fatalf("second run changed %+v", r)
	}

	sync([]string{"big set"}, false)
	has("mods/v1.jar", "v1")
	has("mods/v2.jar", "v2")
	sync([]string{"big set", "far hills"}, false)
	has("mods/v1.jar", "v1")
	has("mods/dh.jar", "dh")
	sync([]string{"far hills"}, false)
	has("mods/v1.jar", "")
	has("mods/dh.jar", "dh")

	// The player's own files and settings survive an update that changes and removes mods.
	os.WriteFile(filepath.Join(game, "mods/mine.jar"), []byte("mine"), 0o644)
	os.WriteFile(filepath.Join(game, "options.txt"), []byte("zoom:v"), 0o644)
	f.publish("2", entry{"a.jar", "a2", ""}, entry{"c.jar", "c", ""})
	sync(nil, false)
	has("mods/a.jar", "a2")
	has("mods/b.jar", "")
	has("mods/c.jar", "c")
	has("mods/mine.jar", "mine")
	has("options.txt", "zoom:v")

	// Damage that keeps size and date is only found by Repair.
	p := filepath.Join(game, "mods/a.jar")
	info, _ := os.Stat(p)
	os.WriteFile(p, []byte("xx"), 0o644)
	os.Chtimes(p, info.ModTime(), info.ModTime())
	if r := sync(nil, true); r.Downloaded != 1 {
		t.Fatalf("repair downloaded %d", r.Downloaded)
	}
	has("mods/a.jar", "a2")
}

func TestBadDownloadLeavesGameAlone(t *testing.T) {
	f := newFakePack(t)
	dir := t.TempDir()
	f.publish("1", entry{"a.jar", "good", ""}, entry{"gone.jar", "x", ""})
	delete(f.files, "/jars/gone.jar")
	p, err := FetchPack(context.Background(), f.URL+"/pack/pack.toml", filepath.Join(dir, "cache"))
	if err != nil {
		t.Fatal(err)
	}
	if _, err := Sync(context.Background(), p, nil, filepath.Join(dir, "game"), filepath.Join(dir, "s"), filepath.Join(dir, "tmp"), false, quiet); err == nil {
		t.Fatal("expected an error")
	}
	if _, err := os.Stat(filepath.Join(dir, "game", "mods")); err == nil {
		t.Fatal("game folder changed after a failed download")
	}
}

// GitHub answers 429 when one address asks for many files in a short time.
func TestBusySiteIsWaitedFor(t *testing.T) {
	allowHTTP = true
	first, most := busyFirst, busyMost
	busyFirst, busyMost = 10*time.Millisecond, 3*time.Second
	defer func() { allowHTTP, busyFirst, busyMost = false, first, most }()
	var hits atomic.Int32
	refuse, after := int32(6), ""
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if hits.Add(1) <= refuse {
			if after != "" {
				w.Header().Set("Retry-After", after)
			}
			w.WriteHeader(429)
			return
		}
		fmt.Fprint(w, "good")
	}))
	defer srv.Close()
	dest := filepath.Join(t.TempDir(), "x")
	get := func() error { return download(context.Background(), srv.URL, dest, "sha256", sum("good"), nil) }
	if err := get(); err != nil {
		t.Fatalf("gave up after %d tries: %v", hits.Load(), err)
	}

	// It stays away as long as the site asks.
	hits.Store(0)
	refuse, after = 1, "1"
	start := time.Now()
	if err := get(); err != nil || time.Since(start) < time.Second {
		t.Fatalf("came back after %v: %v", time.Since(start), err)
	}

	// Too long a wait is an error right away, not a frozen window.
	hits.Store(0)
	after = "3600"
	start = time.Now()
	if err := get(); err == nil || time.Since(start) > time.Second || hits.Load() != 1 {
		t.Fatalf("err %v after %v and %d tries", err, time.Since(start), hits.Load())
	}
}

// With Neoplex installed, a busy site may not keep anyone from playing.
func TestBusySiteDoesNotHoldUpPlaying(t *testing.T) {
	allowHTTP = true
	limit := checkFor
	checkFor = 200 * time.Millisecond
	defer func() { allowHTTP, checkFor = false, limit }()
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { w.WriteHeader(429) }))
	defer srv.Close()
	a := &App{PackURL: srv.URL + "/pack.toml", DataDir: t.TempDir()}
	start := time.Now()
	if _, err := a.checkPack(context.Background(), true); err == nil || time.Since(start) > 2*time.Second {
		t.Fatalf("err %v after %v", err, time.Since(start))
	}
	// Without an install, it keeps waiting.
	ctx, cancel := context.WithTimeout(context.Background(), time.Second)
	defer cancel()
	if _, err := a.checkPack(ctx, false); ctx.Err() == nil {
		t.Fatalf("gave up early: %v", err)
	}
}

func TestHashMismatchIsRefused(t *testing.T) {
	f := newFakePack(t)
	f.files["/x"] = "evil"
	dest := filepath.Join(t.TempDir(), "x")
	ctx, cancel := context.WithTimeout(context.Background(), 500*time.Millisecond)
	defer cancel()
	if err := download(ctx, f.URL+"/x", dest, "sha256", sum("good"), nil); err == nil {
		t.Fatal("accepted a changed file")
	}
	if _, err := os.Stat(dest); err == nil {
		t.Fatal("kept a changed file")
	}
}

func TestUnsafePaths(t *testing.T) {
	for _, p := range []string{"", "../x", "mods/../../x", "/etc/x", `mods\..\..\x`, "C:/x", "a:b"} {
		if _, err := safeJoin("root", p); err == nil {
			t.Errorf("%q was allowed", p)
		}
	}
	f := newFakePack(t)
	f.publish("1", entry{"../../evil.jar", "x", ""})
	if _, err := FetchPack(context.Background(), f.URL+"/pack/pack.toml", t.TempDir()); err == nil {
		t.Error("pack with an escaping path was accepted")
	}
	allowHTTP = false
	if _, err := fetchBytes(context.Background(), f.URL+"/pack/pack.toml"); err == nil {
		t.Error("plain http was accepted")
	}
}

func TestProfile(t *testing.T) {
	spec := profileSpec{Name: "Neoplex", VersionID: "neoforge-21.1.268", GameDir: `C:\g`, Icon: "Grass", MemoryMB: 6144}
	now := time.Date(2026, 1, 2, 3, 4, 5, 0, time.UTC)
	in := `{"profiles":{"abc":{"name":"Mine","javaArgs":"-Xmx2G","odd":1}},"settings":{"keepLauncherOpen":true},"version":4}`
	out, changed, err := applyProfile([]byte(in), spec, now)
	if err != nil || !changed {
		t.Fatal(changed, err)
	}
	var d struct {
		Profiles map[string]map[string]any
		Settings map[string]any
		Version  int
	}
	json.Unmarshal(out, &d)
	if d.Version != 4 || d.Settings["keepLauncherOpen"] != true || d.Profiles["abc"]["odd"] != 1.0 || d.Profiles["abc"]["javaArgs"] != "-Xmx2G" {
		t.Fatalf("other data changed: %s", out)
	}
	n := d.Profiles["neoplex"]
	if n["lastVersionId"] != spec.VersionID || n["gameDir"] != `C:\g` || !strings.HasPrefix(n["javaArgs"].(string), "-Xmx6144M ") {
		t.Fatalf("profile: %v", n)
	}
	if _, changed, _ = applyProfile(out, spec, now.Add(time.Hour)); changed {
		t.Fatal("nothing changed, but it asked for a rewrite")
	}
	// A player's own Java arguments stay; only the memory follows the setting.
	edited := strings.Replace(string(out), n["javaArgs"].(string), "-Dfoo=1 -Xmx2G", 1)
	spec.MemoryMB = 8192
	out, _, _ = applyProfile([]byte(edited), spec, now)
	if !strings.Contains(string(out), `"-Dfoo=1 -Xmx8192M"`) {
		t.Fatalf("java args: %s", out)
	}
	if _, _, err := applyProfile([]byte("not json"), spec, now); err == nil {
		t.Fatal("accepted a broken file")
	}
}

// The Minecraft Launcher can save our profile under an ID of its own.
func TestOneProfile(t *testing.T) {
	dir := t.TempDir()
	game := filepath.Join(dir, "Neoplex")
	p := filepath.Join(dir, "launcher_profiles.json")
	read := func() map[string]map[string]any {
		var d struct{ Profiles map[string]map[string]any }
		b, _ := os.ReadFile(p)
		if err := json.Unmarshal(b, &d); err != nil {
			t.Fatal(err)
		}
		return d.Profiles
	}
	write := func(m map[string]map[string]any) {
		b, _ := json.Marshal(map[string]any{"profiles": m, "version": 4})
		os.WriteFile(p, b, 0o644)
	}
	running := false
	a := &App{DataDir: dir, MinecraftDir: dir, launcherRunning: func() bool { return running }}
	a.Settings.MemoryMB = 4096
	write(nil)
	for i := range 4 { // each update, the launcher gives our profile a new ID
		if err := a.updateProfiles(a.spec("21.1." + strconv.Itoa(i))); err != nil {
			t.Fatal(err)
		}
		m := read()
		if len(m) != 1 {
			t.Fatalf("update %d left %d profiles", i, len(m))
		}
		for _, v := range m {
			write(map[string]map[string]any{"id" + strconv.Itoa(i): v})
		}
	}
	// With the new ID and nothing to change, an open launcher is no problem.
	running = true
	if err := a.updateProfiles(a.spec("21.1.3")); err != nil {
		t.Fatal(err)
	}
	running = false

	own := func(day, args string) map[string]any {
		return map[string]any{"name": "Neoplex", "type": "custom", "gameDir": game, "javaArgs": args, "lastUsed": "2026-12-" + day + "T00:00:00.000Z"}
	}
	other, moved := own("30", "x"), own("30", "y")
	other["name"] = "My Neoplex"
	moved["gameDir"] = filepath.Join(dir, "Elsewhere")
	all := map[string]map[string]any{"neoplex": own("01", "a"), "b": own("20", "-Dmine=1"), "c": own("10", "c"), "other": other, "moved": moved,
		"vanilla": {"name": "", "type": "latest-release", "lastUsed": "1970-01-01T00:00:00.000Z"}}
	write(all)
	before, _ := os.ReadFile(p)
	running = true
	a.TidyProfiles()
	if len(read()) != 6 {
		t.Fatal("changed the file while the launcher was running")
	}
	running = false
	a.TidyProfiles()
	m := read()
	if len(m) != 4 || m["b"]["javaArgs"] != "-Dmine=1" || m["other"] == nil || m["moved"] == nil || m["vanilla"] == nil {
		t.Fatalf("kept %v", m)
	}
	if b, _ := os.ReadFile(p + ".before-cleanup"); string(b) != string(before) {
		t.Fatal("no copy of the old file")
	}
}

func TestRunningLauncherIsNotOverwritten(t *testing.T) {
	dir := t.TempDir()
	p := filepath.Join(dir, "launcher_profiles_microsoft_store.json")
	os.WriteFile(p, []byte(`{"profiles":{}}`), 0o644)
	running := true
	a := &App{DataDir: dir, MinecraftDir: dir, launcherRunning: func() bool { return running }}
	spec := profileSpec{Name: "Neoplex", VersionID: "v", MemoryMB: 4096}
	var u *UserError
	if err := a.updateProfiles(spec); !errors.As(err, &u) {
		t.Fatalf("got %v", err)
	}
	if b, _ := os.ReadFile(p); string(b) != `{"profiles":{}}` {
		t.Fatal("file changed while the launcher was running")
	}
	running = false
	if err := a.updateProfiles(spec); err != nil {
		t.Fatal(err)
	}
	running = true
	if err := a.updateProfiles(spec); err != nil {
		t.Fatalf("no change needed, but got %v", err)
	}
}

func TestPlayerFilesAreNeverOverwritten(t *testing.T) {
	f := newFakePack(t)
	f.publish("1", entry{"a.jar", "ours", ""})
	mc := t.TempDir()
	mine := filepath.Join(mc, "mods", "a.jar")
	os.MkdirAll(filepath.Dir(mine), 0o755)
	os.WriteFile(mine, []byte("mine"), 0o644)
	a := &App{MinecraftDir: mc}

	// Whatever the player picks, the result is a new or empty folder.
	for _, picked := range []string{mc, filepath.Join(mc, "mods")} {
		if got, err := a.SuggestGameDir(picked); err != nil || got != filepath.Join(mc, "Neoplex") {
			t.Fatalf("picked %s, got %s %v", picked, got, err)
		}
	}
	empty := t.TempDir()
	if got, err := a.SuggestGameDir(empty); err != nil || got != empty {
		t.Fatalf("empty folder: %s %v", got, err)
	}
	taken := t.TempDir()
	os.MkdirAll(filepath.Join(taken, "Neoplex", "mods"), 0o755)
	if got, err := a.SuggestGameDir(taken); err == nil {
		t.Fatalf("accepted %s, which already has files", got)
	}

	// If a file of the player's is in the way anyway, it's kept under a new name.
	dir := filepath.Join(mc, "Neoplex")
	p, err := FetchPack(context.Background(), f.URL+"/pack/pack.toml", t.TempDir())
	if err != nil {
		t.Fatal(err)
	}
	own := filepath.Join(dir, "mods", "a.jar")
	os.MkdirAll(filepath.Dir(own), 0o755)
	os.WriteFile(own, []byte("player's"), 0o644)
	if _, err := Sync(context.Background(), p, nil, dir, filepath.Join(dir, stateFileName()), filepath.Join(mc, "tmp"), false, quiet); err != nil {
		t.Fatal(err)
	}
	for path, want := range map[string]string{own: "ours", own + ".old1": "player's", mine: "mine"} {
		if b, _ := os.ReadFile(path); string(b) != want {
			t.Errorf("%s = %q, want %q", path, b, want)
		}
	}
	if got, err := a.SuggestGameDir(dir); err != nil || got != dir {
		t.Errorf("our own folder was refused: %s %v", got, err)
	}
}

func TestFindMinecraftDir(t *testing.T) {
	home := t.TempDir()
	mc := filepath.Join(home, ".minecraft")
	os.MkdirAll(mc, 0o755)
	if _, err := FindMinecraftDir(mc); err == nil {
		t.Error("accepted a folder without the launcher's files")
	}
	os.WriteFile(filepath.Join(mc, "launcher_profiles.json"), []byte("{}"), 0o644)
	for _, p := range []string{mc, home} {
		if got, err := FindMinecraftDir(p); err != nil || got != mc {
			t.Errorf("picked %s, got %s %v", p, got, err)
		}
	}
}

func TestNewerThan(t *testing.T) {
	for _, c := range []struct {
		a, b string
		want bool
	}{{"1.0.1", "1.0.0", true}, {"1.0.1", "1.1.0", false}, {"1.1.0", "1.1.0", false}, {"1.10.0", "1.9.2", true}} {
		if got := newerThan(c.a, c.b); got != c.want {
			t.Errorf("newerThan(%s, %s) = %v", c.a, c.b, got)
		}
	}
}

func TestHexHashAndRedirectGuard(t *testing.T) {
	good := strings.Repeat("a1", 20)
	if !isHexHash(good) {
		t.Fatalf("expected valid hex hash")
	}
	for _, bad := range []string{"", "../evil", "a1/b2", "not-hex!", "abc123"} {
		if isHexHash(bad) {
			t.Errorf("expected invalid hash %q", bad)
		}
	}
	allowHTTP = false
	req, _ := http.NewRequest("GET", "http://example.com/file.jar", nil)
	if err := client.CheckRedirect(req, make([]*http.Request, 1)); err == nil {
		t.Fatal("CheckRedirect must refuse non-HTTPS redirect when !allowHTTP")
	}
	reqHTTPS, _ := http.NewRequest("GET", "https://example.com/file.jar", nil)
	if err := client.CheckRedirect(reqHTTPS, make([]*http.Request, 10)); err == nil {
		t.Fatal("CheckRedirect must cap redirects at 10")
	}
	if err := client.CheckRedirect(reqHTTPS, make([]*http.Request, 1)); err != nil {
		t.Fatalf("CheckRedirect rejected valid HTTPS redirect: %v", err)
	}
}

func TestHasPackUpdateAndIndexHash(t *testing.T) {
	if HasPackUpdate("", "", "0.1.59", "abc") {
		t.Fatal("uninstalled pack should not report update")
	}
	if HasPackUpdate("0.1.59", "abc", "0.1.59", "ABC") {
		t.Fatal("matching version and hash (case-insensitive) should not report update")
	}
	if !HasPackUpdate("0.1.59", "abc", "0.1.59", "def") {
		t.Fatal("different index hash under same version should report update")
	}
	if !HasPackUpdate("0.1.59", "", "0.1.59", "def") {
		t.Fatal("missing installed index hash should report update once")
	}
	if !HasPackUpdate("0.1.58", "abc", "0.1.59", "abc") {
		t.Fatal("different version should report update")
	}

	f := newFakePack(t)
	dir := t.TempDir()
	game := filepath.Join(dir, "game")
	stPath := filepath.Join(dir, "installed.json")
	cache := filepath.Join(dir, "cache")

	f.publish("0.1.59", entry{"core.jar", "build1", ""})
	p1, err := FetchPack(context.Background(), f.URL+"/pack/pack.toml", cache)
	if err != nil {
		t.Fatal(err)
	}
	if p1.IndexHash == "" {
		t.Fatal("FetchPack did not populate IndexHash")
	}
	if _, err := Sync(context.Background(), p1, nil, game, stPath, filepath.Join(dir, "tmp"), false, quiet); err != nil {
		t.Fatal(err)
	}
	st := loadState(stPath)
	if st.IndexHash != p1.IndexHash {
		t.Fatalf("saved IndexHash = %q, want %q", st.IndexHash, p1.IndexHash)
	}
	if HasPackUpdate(st.Version, st.IndexHash, p1.Version, p1.IndexHash) {
		t.Fatal("freshly synced pack should not report update")
	}

	// Publish a rebuilt JAR under the same pack version (beta workflow).
	f.publish("0.1.59", entry{"core.jar", "build2", ""})
	p2, err := FetchPack(context.Background(), f.URL+"/pack/pack.toml", cache)
	if err != nil {
		t.Fatal(err)
	}
	if p2.IndexHash == p1.IndexHash {
		t.Fatal("expected IndexHash to change after rebuilding mod jar")
	}
	if !HasPackUpdate(st.Version, st.IndexHash, p2.Version, p2.IndexHash) {
		t.Fatal("expected update detection when index.toml hash changes under same version")
	}
	if _, err := Sync(context.Background(), p2, nil, game, stPath, filepath.Join(dir, "tmp"), false, quiet); err != nil {
		t.Fatal(err)
	}
	st = loadState(stPath)
	if HasPackUpdate(st.Version, st.IndexHash, p2.Version, p2.IndexHash) {
		t.Fatal("re-synced pack should no longer report update")
	}
}
