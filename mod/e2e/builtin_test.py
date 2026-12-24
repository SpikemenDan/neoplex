"""Checks Neoplex Core's on/off switch for single-player, LAN and Essential worlds without a game client.

Runs the minimal test server with -Dneoplexcore.testBuiltIn=true, which makes Core treat it as a
single-player world's built-in server. Usage: python3 builtin_test.py /tmp/mcmin
"""
import os, subprocess, sys, threading, time

d = sys.argv[1]
args = os.path.join(d, 'user_jvm_args.txt')
marker = os.path.join(d, 'world', 'neoplexcore-enabled')
original = open(args).read()
results = []

def check(name, ok, detail=''):
    results.append(ok)
    print(('PASS ' if ok else 'FAIL ') + name + ('' if ok else '  [' + detail[-300:] + ']'))

def session(cmds):
    p = subprocess.Popen(['bash', 'run.sh', '--nogui'], cwd=d, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                         stderr=subprocess.STDOUT, text=True)
    lines = []
    threading.Thread(target=lambda: [lines.append(l.rstrip()) for l in p.stdout], daemon=True).start()
    t = time.time()
    while not any('Done (' in l for l in lines) and time.time() - t < 400 and p.poll() is None:
        time.sleep(1)
    time.sleep(3)
    out = []
    for c in cmds:
        n = len(lines)
        p.stdin.write(c + '\n'); p.stdin.flush(); time.sleep(2)
        out.append('\n'.join(lines[n:]))
    p.stdin.write('stop\n'); p.stdin.flush()
    try: p.wait(90)
    except Exception: p.kill()
    return out, '\n'.join(lines)

try:
    open(args, 'w').write(original.rstrip() + '\n-Dneoplexcore.testBuiltIn=true\n')
    if os.path.exists(marker): os.remove(marker)

    out, log = session(['ppadmin treasury', 'neoplex', 'neoplex on', 'ppadmin treasury', 'neoplex off', 'ppadmin treasury'])
    check('rules start off in a new world', 'Neoplex Core loaded' not in log.split('Done (')[0], log)
    check('Core commands are hidden while off', 'Unknown' in out[0], out[0])
    check('/neoplex says the rules are off', 'rules are off' in out[1], out[1])
    check('/neoplex on turns them on at once', 'now on in this world' in out[2] and 'Neoplex Core loaded' in out[2], out[2])
    check('Core commands work once on', 'Money issued' in out[3], out[3])
    check('/neoplex off waits for the next world load', 'next opened' in out[4], out[4])
    check('rules stay on until the world closes', 'Money issued' in out[5], out[5])
    check('marker file removed by /neoplex off', not os.path.exists(marker))

    out, log = session(['ppadmin treasury', 'neoplex on'])
    check('rules are off after reopening', 'Unknown' in out[0], out[0])
    check('marker file written by /neoplex on', os.path.exists(marker))

    out, log = session(['ppadmin treasury'])
    check('rules stay on after reopening', 'Neoplex Core loaded' in log and 'Money issued' in out[0], out[0])
    errors = [l for l in log.splitlines() if 'neoplex' in l.lower() and ('ERROR' in l or 'Exception' in l)]
    check('no Core errors in the log', not errors, '\n'.join(errors))
finally:
    open(args, 'w').write(original)
    if os.path.exists(marker): os.remove(marker)

print('%d of %d passed' % (sum(results), len(results)))
sys.exit(0 if all(results) else 1)
