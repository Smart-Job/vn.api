"""Run support tests on a new loopback PostgreSQL cluster, never an existing app DB.

No application config/connection.json is read. Native processes have hidden windows.
The temporary cluster is stopped in finally even when tests fail; artifacts stay local.
"""
from pathlib import Path
import datetime as dt
import json
import os
import re
import secrets
import socket
import shutil
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[3]
OUT = ROOT / 'target' / 'support-step3-tests'
RUN = OUT / (dt.datetime.now().strftime('%Y%m%d-%H%M%S') + '-' + secrets.token_hex(3))
PG = Path(os.environ.get('PG_BIN', str(Path(shutil.which('initdb')).parent) if shutil.which('initdb') else 'C:/Program Files/PostgreSQL/17/bin'))
MAVEN = os.environ.get('MAVEN_BIN') or shutil.which('mvn') or shutil.which('mvn.cmd') or 'C:/Program Files/JetBrains/IntelliJ IDEA 2026.1/plugins/maven/lib/maven3/bin/mvn.cmd'
FLAGS = getattr(subprocess, 'CREATE_NO_WINDOW', 0)


def command(args, *, output=None, env=None):
    process = subprocess.run([str(v) for v in args], cwd=ROOT, stdout=output or subprocess.PIPE,
                             stderr=subprocess.STDOUT, encoding='utf-8', errors='replace',
                             creationflags=FLAGS, env=env)
    if process.returncode:
        raise RuntimeError(f'{Path(str(args[0])).name} failed ({process.returncode}): {(process.stdout or "see test log")[-1600:]}')
    return process.stdout


def main():
    assert PG.joinpath('initdb.exe').is_file()
    assert RUN.resolve().is_relative_to(OUT.resolve())
    RUN.mkdir(parents=True, exist_ok=False)
    with socket.socket() as sock:
        sock.bind(('127.0.0.1', 0))
        port = sock.getsockname()[1]
    jdbc = f'jdbc:postgresql://127.0.0.1:{port}/support_test'
    marker = RUN / 'isolated-cluster.txt'
    marker.write_text(jdbc, encoding='utf-8')
    env = os.environ.copy()
    if not env.get('JAVA_HOME') and Path('C:/Program Files/Java/jdk-23').is_dir():
        env['JAVA_HOME'] = 'C:/Program Files/Java/jdk-23'
    env['PGPASSWORD'] = ''
    started = False
    result = {'sharedDatabaseAccessed': False, 'jdbc': jdbc, 'run': str(RUN.relative_to(ROOT)), 'fullSuite': '--all' in sys.argv}
    print(json.dumps({'phase': 'prepare', **result}), flush=True)
    try:
        command([PG / 'initdb.exe', '-D', RUN / 'postgres', '-U', 'support_test_user', '--auth=trust', '-E', 'UTF8', '--locale=C'], env=env)
        # The server must not inherit captured pipes from pg_ctl on Windows.
        with (RUN / 'pg-start.log').open('w', encoding='utf-8') as log:
            command([PG / 'pg_ctl.exe', '-D', RUN / 'postgres', '-l', RUN / 'postgres.log', '-o', f'-p {port} -h 127.0.0.1 -c shared_buffers=16MB', '-w', 'start'], output=log, env=env)
        started = True
        command([PG / 'createdb.exe', '-h', '127.0.0.1', '-p', port, '-U', 'support_test_user', 'support_test'], env=env)
        log_path = RUN / 'maven-tests.log'
        with log_path.open('w', encoding='utf-8') as log:
            args = [MAVEN, *([] if '--online' in sys.argv else ['-o']), '-B', '-Dmaven.compiler.proc=full', '-Duser.timezone=UTC']
            if '--all' not in sys.argv:
                args.append('-Dtest=Support*Test')
            args.extend(['-Dsupport.test.isolated=true', f'-Dsupport.test.jdbc-url={jdbc}', f'-Dsupport.test.cluster-marker={marker}', 'package' if '--all' in sys.argv else 'test'])
            command(args, output=log, env=env)
        result['testsPassed'] = True
        log_text = log_path.read_text(encoding='utf-8', errors='replace')
        # Old Surefire XML files can remain after moving/removing a test; use this invocation's final summary.
        totals = re.findall(r'^\[INFO\] Tests run: (\d+), Failures: (\d+), Errors: (\d+), Skipped: (\d+)\s*$', log_text, re.MULTILINE)
        if not totals:
            raise RuntimeError('Maven succeeded without a final test summary')
        result['testCounts'] = dict(zip(('tests', 'failures', 'errors', 'skipped'), map(int, totals[-1])))
        print(log_text[-8000:], flush=True)
    except Exception as exc:
        result['testsPassed'] = False
        print(str(exc), flush=True)
        log_path = RUN / 'maven-tests.log'
        if log_path.exists():
            print(log_path.read_text(encoding='utf-8', errors='replace')[-16000:], flush=True)
    finally:
        status = subprocess.run([str(PG / 'pg_ctl.exe'), '-D', str(RUN / 'postgres'), 'status'], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, creationflags=FLAGS)
        if status.returncode == 0:
            with (RUN / 'pg-stop.log').open('w', encoding='utf-8') as log:
                command([PG / 'pg_ctl.exe', '-D', RUN / 'postgres', '-m', 'fast', '-w', 'stop'], output=log, env=env)
        status = subprocess.run([str(PG / 'pg_ctl.exe'), '-D', str(RUN / 'postgres'), 'status'], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, creationflags=FLAGS)
        result['clusterStopped'] = status.returncode != 0
        (RUN / 'result.json').write_text(json.dumps(result, indent=2), encoding='utf-8')
        (OUT / 'latest-result.json').write_text(json.dumps(result, indent=2), encoding='utf-8')
        print(json.dumps(result), flush=True)
    return 0 if result.get('testsPassed') else 1


if __name__ == '__main__':
    sys.exit(main())
