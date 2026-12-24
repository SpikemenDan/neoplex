package core

import (
	"encoding/json"
	"net"
	"time"
)

// On Linux the server can run in the background, without a window. Every
// copy of the app that opens then follows and controls that one over a
// socket that only the host's own account can reach.

// request is what a follower asks of the copy that runs the server.
type request struct {
	Command string `json:"command,omitempty"`
	Stop    bool   `json:"stop,omitempty"`
	Kill    bool   `json:"kill,omitempty"`
}

// news is what the follower gets back whenever something changed.
type news struct {
	Status ServerStatus `json:"status"`
	Lines  []string     `json:"lines,omitempty"`
}

type remote struct {
	conn net.Conn
	enc  *json.Encoder
}

func (r *remote) ask(q request) error {
	_ = r.conn.SetWriteDeadline(time.Now().Add(3 * time.Second))
	return r.enc.Encode(q)
}

const newsEvery = 250 * time.Millisecond

// serve answers one follower until either side is gone.
func (p *Process) serve(c net.Conn, stop func()) {
	defer c.Close()
	go func() {
		d := json.NewDecoder(c)
		for {
			var q request
			if d.Decode(&q) != nil {
				c.Close()
				return
			}
			switch {
			case q.Stop:
				stop()
			case q.Kill:
				p.Kill()
			case q.Command != "":
				_ = p.Send(q.Command)
			}
		}
	}()
	enc := json.NewEncoder(c)
	seen, last, first := 0, ServerStatus{}, true
	for {
		p.mu.Lock()
		n := news{Status: p.status}
		if fresh := min(p.total-seen, len(p.lines)); fresh > 0 {
			n.Lines = append(n.Lines, p.lines[len(p.lines)-fresh:]...)
		}
		seen = p.total
		p.mu.Unlock()
		if first || len(n.Lines) > 0 || n.Status != last {
			_ = c.SetWriteDeadline(time.Now().Add(5 * time.Second))
			if enc.Encode(n) != nil {
				return
			}
			first, last = false, n.Status
		}
		time.Sleep(newsEvery)
	}
}

// follow shows the server that the other end of c runs, until that ends.
func (p *Process) follow(c net.Conn) error {
	d := json.NewDecoder(c)
	var n news
	_ = c.SetReadDeadline(time.Now().Add(5 * time.Second))
	if err := d.Decode(&n); err != nil {
		c.Close()
		return err
	}
	_ = c.SetReadDeadline(time.Time{})
	done := make(chan struct{})
	p.mu.Lock()
	p.remote, p.done = &remote{conn: c, enc: json.NewEncoder(c)}, done
	p.mu.Unlock()
	take := func() {
		p.mu.Lock()
		p.status = n.Status
		for _, l := range n.Lines {
			p.add(l)
		}
		p.mu.Unlock()
		p.notify()
	}
	take() // the caller looks at the status right away
	go func() {
		for {
			n = news{}
			if d.Decode(&n) != nil {
				break
			}
			take()
		}
		c.Close()
		p.mu.Lock()
		p.remote = nil
		if ph := p.status.Phase; ph != Stopped {
			p.status = ServerStatus{Since: time.Now(), Crashed: ph != Stopping}
		}
		p.mu.Unlock()
		close(done)
		p.notify()
	}()
	return nil
}

// Following reports whether another copy of the app runs the server. This
// one can then close without stopping it.
func (p *Process) Following() bool {
	p.mu.Lock()
	defer p.mu.Unlock()
	return p.remote != nil
}
