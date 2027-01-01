package core

import (
	"context"
	"net/http"
	"net/http/httptest"
	"testing"
)

func setChannel(t *testing.T, ch string) {
	t.Helper()
	old := channel
	channel = ch
	t.Cleanup(func() { channel = old })
}

func TestChannelReleaseAndBetaIsolation(t *testing.T) {
	setChannel(t, "release")
	oldProduct := Product
	t.Cleanup(func() { Product = oldProduct })

	if IsBeta() {
		t.Fatal("release channel reported IsBeta=true")
	}
	if PlayerTitle() != "Neoplex Launcher" || ServerTitle() != "Neoplex Server" {
		t.Fatalf("unexpected release titles: %q, %q", PlayerTitle(), ServerTitle())
	}
	if ProfileName() != "Neoplex" || ProfileKey() != "neoplex" || FolderName() != "Neoplex" {
		t.Fatalf("unexpected release profile/folder: %q, %q, %q", ProfileName(), ProfileKey(), FolderName())
	}
	if PackBranch() != "main" || TagPrefix() != "launcher-v" {
		t.Fatalf("unexpected release branch/tag: %q, %q", PackBranch(), TagPrefix())
	}
	if ServerFolderName() != "Neoplex Server" || ServerUnitName() != "neoplex-server.service" || ServerMenuID() != "dev.neoplex.server" || ServerBinName() != "neoplex-server" {
		t.Fatalf("unexpected release server ids")
	}
	if DefaultPackURLForChannel() != DefaultPackURL || DefaultServerPackURLForChannel() != DefaultServerPackURL {
		t.Fatalf("release URLs drifted from defaults")
	}

	setChannel(t, "beta")
	if !IsBeta() {
		t.Fatal("beta channel reported IsBeta=false")
	}
	if PlayerTitle() != "Neoplex Launcher Beta" || ServerTitle() != "Neoplex Server Beta" {
		t.Fatalf("unexpected beta titles: %q, %q", PlayerTitle(), ServerTitle())
	}
	if ProfileName() != "Neoplex Beta" || ProfileKey() != "neoplex-beta" || FolderName() != "Neoplex Beta" {
		t.Fatalf("unexpected beta profile/folder: %q, %q, %q", ProfileName(), ProfileKey(), FolderName())
	}
	if stateFileName() != "neoplex-launcher-beta.json" || serverStateFileName() != "neoplex-server-beta.json" {
		t.Fatalf("unexpected beta state files: %q, %q", stateFileName(), serverStateFileName())
	}
	if PackBranch() != "beta" || TagPrefix() != "launcher-beta-v" {
		t.Fatalf("unexpected beta branch/tag: %q, %q", PackBranch(), TagPrefix())
	}
	if ServerFolderName() != "Neoplex Server Beta" || ServerUnitName() != "neoplex-server-beta.service" || ServerMenuID() != "dev.neoplex.server.beta" || ServerBinName() != "neoplex-server-beta" {
		t.Fatalf("unexpected beta server ids")
	}
	if ServerRunName() != "Neoplex Server Beta" || ServerAgentName() != "dev.neoplex.server.beta" {
		t.Fatalf("unexpected beta autostart ids")
	}
	if DefaultPackURLForChannel() == DefaultPackURL || DefaultServerPackURLForChannel() == DefaultServerPackURL {
		t.Fatalf("beta URLs must differ from release URLs")
	}
	if updateSuffix != "" {
		Product = "Launcher"
		if want := "Neoplex-Launcher-Beta" + updateSuffix; updateFile() != want {
			t.Fatalf("beta player updateFile: got %q, want %q", updateFile(), want)
		}
		Product = "Server"
		if want := "Neoplex-Server-Beta" + updateSuffix; updateFile() != want {
			t.Fatalf("beta server updateFile: got %q, want %q", updateFile(), want)
		}
	}
}

func TestLatestBetaVersion(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		_, _ = w.Write([]byte(`[
			{"tag_name": "launcher-v9.9.9", "draft": false},
			{"tag_name": "launcher-beta-v1.5.0", "draft": true},
			{"tag_name": "launcher-beta-v1.4.2", "draft": false},
			{"tag_name": "launcher-beta-v1.4.1", "draft": false},
			{"tag_name": "core-v0.29.0", "draft": false}
		]`))
	}))
	defer srv.Close()

	if got := latestBetaVersion(context.Background(), srv.URL, betaTagPrefix, "1.4.0"); got != "1.4.2" {
		t.Fatalf("got %q, want 1.4.2", got)
	}
	if got := latestBetaVersion(context.Background(), srv.URL, betaTagPrefix, "1.4.2"); got != "" {
		t.Fatalf("got %q, want empty when already current", got)
	}
	if got := latestBetaVersion(context.Background(), srv.URL, betaTagPrefix, "2.0.0"); got != "" {
		t.Fatalf("got %q, want empty when ahead", got)
	}
}

func TestBranchHelpersAndFetch(t *testing.T) {
	for _, good := range []string{"beta", "main", "dev/spikygummy/201-fix", "agent/202-loot-map", "release-1.0_a"} {
		if !ValidBranch(good) {
			t.Errorf("expected valid branch %q", good)
		}
	}
	for _, bad := range []string{"", "../main", "a//b", "trailing/", "has space", "bad?query"} {
		if ValidBranch(bad) {
			t.Errorf("expected invalid branch %q", bad)
		}
	}

	setChannel(t, "beta")
	if got := PackURLForBranch("dev/spikygummy/201-fix"); got != "https://raw.githubusercontent.com/SpikemenDan/neoplex/dev/spikygummy/201-fix/pack/packwiz/pack.toml" {
		t.Fatalf("PackURLForBranch: %q", got)
	}
	if got := ServerPackURLForBranch("../bad"); got != "https://raw.githubusercontent.com/SpikemenDan/neoplex/beta/pack/packwiz-server/pack.toml" {
		t.Fatalf("ServerPackURLForBranch fallback: %q", got)
	}

	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		_, _ = w.Write([]byte(`[
			{"name": "main"},
			{"name": "gh-pages"},
			{"name": "beta"},
			{"name": "dev/spikygummy/201-fix"},
			{"name": "agent/205-docs"},
			{"name": "bad branch"},
			{"name": "agent/205-docs"}
		]`))
	}))
	defer srv.Close()

	got := fetchBranches(context.Background(), srv.URL)
	want := []string{"beta", "agent/205-docs", "dev/spikygummy/201-fix", "main"}
	if len(got) != len(want) {
		t.Fatalf("fetchBranches len: got %v, want %v", got, want)
	}
	for i := range want {
		if got[i] != want[i] {
			t.Fatalf("fetchBranches[%d]: got %v, want %v", i, got, want)
		}
	}

	// Offline/error fallback always keeps beta.
	errSrv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusInternalServerError)
	}))
	defer errSrv.Close()
	if fb := fetchBranches(context.Background(), errSrv.URL); len(fb) != 1 || fb[0] != "beta" {
		t.Fatalf("fallback: got %v, want [beta]", fb)
	}
}

func TestFetchBranchesPagination(t *testing.T) {
	var pageSrv *httptest.Server
	pageSrv = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		if r.URL.Query().Get("page") == "2" {
			_, _ = w.Write([]byte(`[{"name": "dev/sonic/204-ui"}]`))
			return
		}
		w.Header().Set("Link", `<`+pageSrv.URL+`?page=2>; rel="next"`)
		_, _ = w.Write([]byte(`[{"name": "beta"}, {"name": "main"}]`))
	}))
	defer pageSrv.Close()

	got := fetchBranches(context.Background(), pageSrv.URL)
	want := []string{"beta", "dev/sonic/204-ui", "main"}
	if len(got) != len(want) {
		t.Fatalf("paginated fetchBranches: got %v, want %v", got, want)
	}
	for i := range want {
		if got[i] != want[i] {
			t.Fatalf("paginated fetchBranches[%d]: got %v, want %v", i, got, want)
		}
	}
}

func TestNewerThanPreRelease(t *testing.T) {
	cases := []struct {
		a, b string
		want bool
	}{
		{"1.10.0", "1.9.2", true},
		{"1.5.1", "1.5.1", false},
		{"1.5.2", "1.5.2-rc1", true},
		{"1.5.2-rc1", "1.5.2", false},
		{"1.5.2-rc2", "1.5.2-rc1", true},
		{"1.5.2-rc10", "1.5.2-rc2", true},
		{"1.5.2-rc2", "1.5.2-rc10", false},
		{"1.5.2-beta.10", "1.5.2-beta.2", true},
		{"bad", "1.0.0", false},
	}
	for _, tc := range cases {
		if got := newerThan(tc.a, tc.b); got != tc.want {
			t.Errorf("newerThan(%q, %q) = %v, want %v", tc.a, tc.b, got, tc.want)
		}
	}
}

func TestNextPageURLOriginAndBetaOptions(t *testing.T) {
	base := "https://api.github.com/repos/SpikemenDan/neoplex/branches?per_page=100"
	good := `<https://api.github.com/repos/SpikemenDan/neoplex/branches?page=2>; rel="next"`
	if got := nextPageURL(good, base); got != "https://api.github.com/repos/SpikemenDan/neoplex/branches?page=2" {
		t.Fatalf("expected valid same-origin Link, got %q", got)
	}
	for _, bad := range []string{
		`<https://evil.example/branches?page=2>; rel="next"`,
		`<http://api.github.com/repos/SpikemenDan/neoplex/branches?page=2>; rel="next"`,
		`<https://user:pass@api.github.com/repos/SpikemenDan/neoplex/branches?page=2>; rel="next"`,
		`<javascript:alert(1)>; rel="next"`,
	} {
		if got := nextPageURL(bad, base); got != "" {
			t.Errorf("expected empty URL for %q, got %q", bad, got)
		}
	}

	setChannel(t, "beta")
	if available(Option{ID: "voxy"}) {
		t.Error("expected voxy hidden in beta")
	}
	if available(Option{ID: "sound physics"}) {
		t.Error("expected sound physics hidden in beta")
	}
	if !available(Option{ID: "custom shaders"}) {
		t.Error("expected unrelated optional mod allowed in beta")
	}
	setChannel(t, "release")
	if !available(Option{ID: "sound physics"}) {
		t.Error("expected sound physics allowed in release")
	}
}
