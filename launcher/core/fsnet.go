// Package core does the launcher's work: it syncs the packwiz pack, installs
// NeoForge and keeps the Neoplex profile in the official Minecraft Launcher.
// It never reads or stores any Minecraft or Microsoft account data.
package core

import (
	"context"
	"crypto/sha1"
	"crypto/sha256"
	"crypto/sha512"
	"encoding/hex"
	"errors"
	"fmt"
	"hash"
	"io"
	"math/rand/v2"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"regexp"
	"strconv"
	"strings"
	"sync"
	"time"
)

// UserError is a problem the player can do something about.
type UserError struct {
	Msg     string
	Label   string // optional button
	URL     string // what the button opens
	Err     error
	Command string // what to run in a terminal, if that helps
}

func (e *UserError) Error() string {
	if e.Err != nil {
		return e.Msg + " (" + e.Err.Error() + ")"
	}
	return e.Msg
}
func (e *UserError) Unwrap() error { return e.Err }

// Progress is one update for the screen. Total 0 means "length unknown".
type Progress struct {
	Step        string
	Done, Total int64
}

var hexHashRE = regexp.MustCompile(`^[0-9a-fA-F]{32,128}$`)

func isHexHash(s string) bool { return hexHashRE.MatchString(s) }

var client = &http.Client{
	CheckRedirect: func(req *http.Request, via []*http.Request) error {
		if len(via) >= 10 {
			return errors.New("too many redirects")
		}
		if req.URL.Scheme != "https" && !allowHTTP {
			return fmt.Errorf("refusing redirect that isn't https: %s", req.URL.Redacted())
		}
		return nil
	},
	Transport: &http.Transport{
		Proxy:                 http.ProxyFromEnvironment,
		ResponseHeaderTimeout: 30 * time.Second,
		TLSHandshakeTimeout:   15 * time.Second,
		MaxIdleConnsPerHost:   8,
		ForceAttemptHTTP2:     true,
	},
}

const userAgent = "Neoplex-Launcher"

func newHash(format string) (hash.Hash, error) {
	switch strings.ToLower(format) {
	case "sha1":
		return sha1.New(), nil
	case "sha256":
		return sha256.New(), nil
	case "sha512":
		return sha512.New(), nil
	}
	return nil, fmt.Errorf("unsupported hash format %q", format)
}

func hashBytes(format string, b []byte) (string, error) {
	h, err := newHash(format)
	if err != nil {
		return "", err
	}
	h.Write(b)
	return hex.EncodeToString(h.Sum(nil)), nil
}

func hashFile(format, path string) (string, error) {
	h, err := newHash(format)
	if err != nil {
		return "", err
	}
	f, err := os.Open(path)
	if err != nil {
		return "", err
	}
	defer f.Close()
	if _, err := io.Copy(h, f); err != nil {
		return "", err
	}
	return hex.EncodeToString(h.Sum(nil)), nil
}

// allowHTTP lets tests use a local server.
var allowHTTP = false

type permanentError struct{ error }

// busyError is a site asking for fewer requests. wait is how long it wants us
// to stay away, 0 if it didn't say.
type busyError struct {
	error
	wait time.Duration
}

func busy(res *http.Response, err error) error {
	after := res.Header.Get("Retry-After")
	if s, e := strconv.Atoi(after); e == nil && s > 0 {
		return busyError{err, time.Duration(s) * time.Second}
	}
	if t, e := http.ParseTime(after); e == nil {
		return busyError{err, max(time.Until(t), 0)}
	}
	return busyError{err, 0}
}

func open(ctx context.Context, rawURL string) (io.ReadCloser, int64, error) {
	u, err := url.Parse(rawURL)
	if err != nil {
		return nil, 0, permanentError{err}
	}
	if u.Scheme != "https" && !allowHTTP {
		return nil, 0, permanentError{fmt.Errorf("refusing a download that isn't https: %s", rawURL)}
	}
	req, err := http.NewRequestWithContext(ctx, "GET", rawURL, nil)
	if err != nil {
		return nil, 0, permanentError{err}
	}
	req.Header.Set("User-Agent", userAgent)
	res, err := client.Do(req)
	if err != nil {
		return nil, 0, err
	}
	if res.StatusCode != 200 {
		res.Body.Close()
		err := fmt.Errorf("%s answered %s", u.Host, res.Status)
		if res.StatusCode == 404 || res.StatusCode == 403 || res.StatusCode == 410 {
			return nil, 0, permanentError{err}
		}
		if res.StatusCode == 429 || res.StatusCode == 503 {
			return nil, 0, busy(res, err)
		}
		return nil, 0, err
	}
	return res.Body, res.ContentLength, nil
}

// stallReader cancels a transfer that has sent nothing for a while.
type stallReader struct {
	r io.Reader
	t *time.Timer
}

const stallAfter = 45 * time.Second

func (s stallReader) Read(p []byte) (int, error) {
	n, err := s.r.Read(p)
	s.t.Reset(stallAfter)
	return n, err
}

// A busy site gets longer and longer breaks, up to busyMost in all. The pack
// is hundreds of small files from GitHub, which limits requests per address.
var (
	busyFirst = 5 * time.Second
	busyMost  = 3 * time.Minute
)

// onBusy hears about every wait for a busy site.
var onBusy = func(err error, wait time.Duration) {}

func retry(ctx context.Context, f func(context.Context) error) error {
	var waited time.Duration
	pause := busyFirst
	for tries := 1; ; {
		err := f(ctx)
		if err == nil {
			return nil
		}
		var p permanentError
		if errors.As(err, &p) || ctx.Err() != nil {
			return err
		}
		var wait time.Duration
		var b busyError
		if errors.As(err, &b) {
			// The extra bit keeps parallel downloads from all coming back at once.
			wait = max(b.wait, pause) + rand.N(pause/2)
			pause *= 2
			if waited += wait; waited > busyMost {
				return err
			}
			onBusy(err, wait)
		} else {
			if tries == 4 {
				return err
			}
			wait = time.Duration(tries*tries) * time.Second
			tries++
		}
		select {
		case <-time.After(wait):
		case <-ctx.Done():
			return ctx.Err()
		}
	}
}

func fetchBytes(ctx context.Context, rawURL string) ([]byte, error) {
	var out []byte
	err := retry(ctx, func(ctx context.Context) error {
		ctx, cancel := context.WithCancel(ctx)
		defer cancel()
		body, _, err := open(ctx, rawURL)
		if err != nil {
			return err
		}
		defer body.Close()
		t := time.AfterFunc(stallAfter, cancel)
		defer t.Stop()
		out, err = io.ReadAll(io.LimitReader(stallReader{body, t}, 32<<20))
		return err
	})
	return out, err
}

// download saves a URL to dest, but only if its hash matches. dest is never
// left half-written.
func download(ctx context.Context, rawURL, dest, format, want string, onBytes func(int64)) error {
	if err := os.MkdirAll(filepath.Dir(dest), 0o755); err != nil {
		return err
	}
	return retry(ctx, func(ctx context.Context) error {
		ctx, cancel := context.WithCancel(ctx)
		defer cancel()
		h, err := newHash(format)
		if err != nil {
			return permanentError{err}
		}
		body, _, err := open(ctx, rawURL)
		if err != nil {
			return err
		}
		defer body.Close()
		t := time.AfterFunc(stallAfter, cancel)
		defer t.Stop()

		tmp := dest + ".part"
		f, err := os.Create(tmp)
		if err != nil {
			return permanentError{err}
		}
		var got int64
		w := io.MultiWriter(f, h, writerFunc(func(p []byte) {
			got += int64(len(p))
			if onBytes != nil {
				onBytes(int64(len(p)))
			}
		}))
		_, err = io.Copy(w, stallReader{body, t})
		if cerr := f.Close(); err == nil {
			err = cerr
		}
		if err == nil {
			if sum := hex.EncodeToString(h.Sum(nil)); !strings.EqualFold(sum, want) {
				err = fmt.Errorf("%s arrived damaged or was changed (hash mismatch)", filepath.Base(dest))
			}
		}
		if err == nil {
			err = os.Rename(tmp, dest)
		}
		if err != nil {
			os.Remove(tmp)
			if onBytes != nil {
				onBytes(-got)
			}
		}
		return err
	})
}

type writerFunc func([]byte)

func (f writerFunc) Write(p []byte) (int, error) { f(p); return len(p), nil }

// parallel runs jobs with a limit and stops at the first error.
func parallel[T any](ctx context.Context, limit int, items []T, f func(context.Context, T) error) error {
	ctx, cancel := context.WithCancel(ctx)
	defer cancel()
	ch := make(chan T)
	var wg sync.WaitGroup
	var once sync.Once
	var first error
	for i := 0; i < limit; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			for it := range ch {
				if err := f(ctx, it); err != nil {
					once.Do(func() { first = err; cancel() })
				}
			}
		}()
	}
feed:
	for _, it := range items {
		select {
		case ch <- it:
		case <-ctx.Done():
			break feed
		}
	}
	close(ch)
	wg.Wait()
	if first == nil {
		return ctx.Err()
	}
	return first
}

// safeJoin joins a slash path from the internet onto root and refuses
// anything that would land outside it.
func safeJoin(root, rel string) (string, error) {
	p := filepath.FromSlash(rel)
	if rel == "" || strings.Contains(rel, "\\") || strings.Contains(rel, ":") || !filepath.IsLocal(p) {
		return "", fmt.Errorf("unsafe file path %q", rel)
	}
	return filepath.Join(root, p), nil
}

func writeFileAtomic(path string, b []byte) error {
	if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
		return err
	}
	tmp := path + ".neoplex-tmp"
	if err := os.WriteFile(tmp, b, 0o644); err != nil {
		return err
	}
	if err := os.Rename(tmp, path); err != nil {
		os.Remove(tmp)
		return err
	}
	return nil
}
