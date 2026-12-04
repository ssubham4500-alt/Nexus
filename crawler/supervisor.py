#!/usr/bin/env python3
"""
NEXUS 24/7 Crawler Watchdog Supervisor.
Ensures continuous crawler uptime:
- Recovers any interrupted queue jobs after unclean exit
- Auto-restarts crawler.py on crash with exponential backoff
- Logs crash/restart diagnostics into SQLite crawler_stats
"""

import os
import signal
import subprocess
import sys
import time

from db import connect_sync, get_db_path, init_db, recover_stuck_queue, set_stat

SUPERVISOR_RUNNING = True
CHILD_PROC = None


def handle_signal(_sig, _frame):
    global SUPERVISOR_RUNNING
    SUPERVISOR_RUNNING = False
    if CHILD_PROC and CHILD_PROC.poll() is None:
        CHILD_PROC.terminate()


def main():
    global CHILD_PROC
    signal.signal(signal.SIGTERM, handle_signal)
    signal.signal(signal.SIGINT, handle_signal)

    db_path = init_db(get_db_path())
    crawler_script = os.path.join(os.path.dirname(os.path.abspath(__file__)), "crawler.py")
    backoff_sec = 3
    restarts = 0

    print(f"[NEXUS Supervisor] Watching 24/7 crawler (DB: {db_path})")

    while SUPERVISOR_RUNNING:
        conn = connect_sync(db_path)
        recovered = recover_stuck_queue(conn)
        set_stat(conn, "supervisor_restarts", restarts)
        set_stat(conn, "supervisor_started_at", int(time.time()))
        conn.close()

        if recovered:
            print(f"[NEXUS Supervisor] Reset {recovered} in-flight URLs before launch.")

        cmd = [sys.executable, crawler_script, "--continuous"]
        if restarts == 0 and os.environ.get("FETCH_TRANCO_ON_BOOT", "false").lower() == "true":
            cmd.append("--fetch-tranco")

        start_ts = time.time()
        CHILD_PROC = subprocess.Popen(cmd)
        stalled = False
        while SUPERVISOR_RUNNING:
            ret = CHILD_PROC.poll()
            if ret is not None:
                break
            time.sleep(15)
            elapsed = time.time() - start_ts
            if elapsed > 120:
                try:
                    hconn = connect_sync(db_path)
                    row = hconn.execute(
                        "SELECT value FROM crawler_stats WHERE key = 'crawler_heartbeat'"
                    ).fetchone()
                    hconn.close()
                    hb = float(row["value"]) if row else 0.0
                    if hb > 0 and (time.time() - hb) > 120.0:
                        stalled = True
                        print(
                            f"[NEXUS Supervisor] Heartbeat stale for {int(time.time() - hb)}s; terminating stalled crawler..."
                        )
                        CHILD_PROC.terminate()
                        try:
                            CHILD_PROC.wait(timeout=10)
                        except subprocess.TimeoutExpired:
                            CHILD_PROC.kill()
                        break
                except Exception:
                    pass

        exit_code = CHILD_PROC.wait()
        runtime = time.time() - start_ts

        if not SUPERVISOR_RUNNING or (exit_code == 0 and not stalled):
            print(f"[NEXUS Supervisor] Crawler exited cleanly (code={exit_code}). Stopping.")
            break

        restarts += 1
        # Reset backoff if child ran stably for > 5 minutes
        if runtime > 300:
            backoff_sec = 3
        else:
            backoff_sec = min(60, backoff_sec * 2)

        print(f"[NEXUS Supervisor] Crawler exited with code={exit_code} (stalled={stalled}) after {runtime:.1f}s. Restarting in {backoff_sec}s...")
        time.sleep(backoff_sec)


if __name__ == "__main__":
    main()
