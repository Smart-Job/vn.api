"""Run real HTTP/WebSocket tests on a new PostgreSQL cluster. Never reads .env or an application DB."""
from pathlib import Path
import json
import os
import shutil
import socket
import subprocess
import uuid

ROOT = Path(__file__).resolve().parents[3]
RUN = ROOT / 'target' / ('recruitment-chat-test-' + uuid.uuid4().hex[:8])
PG = Path(os.environ.get('PG_BIN', 'C:/Program Files/PostgreSQL/17/bin'))
MAVEN = os.environ.get('MAVEN_CMD') or shutil.which('mvn') or str(ROOT / 'mvnw.cmd')
FLAGS = getattr(subprocess, 'CREATE_NO_WINDOW', 0)
env = os.environ.copy()
env['PGPASSWORD'] = ''


def command(args, output=None):
    result = subprocess.run([str(x) for x in args], cwd=ROOT, env=env,
        stdout=output or subprocess.PIPE, stderr=subprocess.STDOUT, encoding='utf-8', errors='replace',
        creationflags=FLAGS, timeout=600)
    if result.returncode:
        raise RuntimeError((result.stdout or 'See maven-tests.log')[-2000:])


def main():
    RUN.mkdir(parents=True, exist_ok=False)
    with socket.socket() as sock:
        sock.bind(('127.0.0.1', 0))
        port = sock.getsockname()[1]
    started = False
    result = {'sharedDatabaseAccessed': False, 'run': str(RUN)}
    try:
        command([PG / 'initdb.exe', '-D', RUN / 'postgres', '-U', 'chat_test_user', '--auth=trust', '-E', 'UTF8', '--locale=C'])
        with (RUN / 'start.log').open('w', encoding='utf-8') as log:
            command([PG / 'pg_ctl.exe', '-D', RUN / 'postgres', '-l', RUN / 'postgres.log', '-o',
                     f'-p {port} -h 127.0.0.1 -c shared_buffers=16MB', '-w', 'start'], log)
        started = True
        command([PG / 'createdb.exe', '-h', '127.0.0.1', '-p', port, '-U', 'chat_test_user', 'chat_test'])
        print(json.dumps({'phase': 'testing', 'log': str(RUN / 'maven-tests.log')}), flush=True)
        tests = os.environ.get('CHAT_TESTS', 'RecruitmentChatIntegrationTest,AdminApiBoundaryTest,EmployerDashboardApiTest,NotificationStreamRegistryTest,ConversationServiceTest,EmployerPostServiceTest,AdminDashboardFinanceTest')
        with (RUN / 'maven-tests.log').open('w', encoding='utf-8') as log:
            args = [MAVEN, '-o', '-B', '-Dmaven.compiler.proc=full', '-Duser.timezone=UTC',
                    f'-Dchat.test.jdbc-url=jdbc:postgresql://127.0.0.1:{port}/chat_test', f'-Dtest={tests}']
            agent = Path.home() / '.m2/repository/net/bytebuddy/byte-buddy-agent/1.17.8/byte-buddy-agent-1.17.8.jar'
            if agent.exists():
                args.append(f'-DargLine=-Duser.timezone=UTC -javaagent:{agent.as_posix()}')
            args.append('test')
            command(args, log)
        result['passed'] = True
    except Exception as exc:
        result['passed'] = False
        print(str(exc), flush=True)
    finally:
        if started:
            with (RUN / 'stop.log').open('w', encoding='utf-8') as log:
                command([PG / 'pg_ctl.exe', '-D', RUN / 'postgres', '-m', 'fast', '-w', 'stop'], log)
        result['clusterStopped'] = started
        (RUN / 'result.json').write_text(json.dumps(result, indent=2), encoding='utf-8')
        print(json.dumps(result), flush=True)
    return 0 if result.get('passed') else 1


if __name__ == '__main__':
    raise SystemExit(main())
