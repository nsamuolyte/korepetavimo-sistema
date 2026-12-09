"""Live, synthetic-only HTTP smoke test. No payments, uploads, removals or real account data."""
import argparse
import getpass
import json
from pathlib import Path
import sys
import time
from urllib.parse import urlparse
from html.parser import HTMLParser

sys.path.insert(0, str(Path(__file__).parent / 'rag-eval'))
from evaluate import Session, Page


class FormPage(HTMLParser):
    def __init__(self, html):
        super().__init__(convert_charrefs=True)
        self.hidden_student = None
        self.conversation = None
        self.generated = None
        self.feed(html)

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == 'input' and attrs.get('name') == 'studentId' and attrs.get('type') == 'hidden':
            self.hidden_student = attrs.get('value')
        if tag == 'input' and attrs.get('name') == 'conversationId':
            self.conversation = attrs.get('value')
        if 'data-ai-generated' in attrs:
            self.generated = attrs['data-ai-generated'] == 'true'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--base', default='http://127.0.0.1:8080')
    parser.add_argument('--out', type=Path, default=Path('perf/rag-eval/results/sprint3-smoke.json'))
    parser.add_argument('--synthetic-only', action='store_true', required=True)
    args = parser.parse_args()
    if urlparse(args.base).hostname not in {'localhost', '127.0.0.1', '::1'}:
        parser.error('This smoke suite is intentionally limited to a local synthetic deployment.')
    password = getpass.getpass('Demo account password [Enter for Demo12345]: ') or 'Demo12345'
    rows = []

    def run(name, check):
        start = time.perf_counter()
        try:
            passed, detail = check()
        except Exception as e:
            passed, detail = False, type(e).__name__
        row = dict(name=name, passed=bool(passed), elapsed_ms=round((time.perf_counter() - start) * 1000), detail=detail)
        rows.append(row)
        print(('PASS' if passed else 'FAIL'), name, detail, flush=True)
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_text(json.dumps(rows, indent=2, ensure_ascii=False), encoding='utf-8')

    accounts = {}
    for role, email in {'student':'lukas@demo.lt', 'guardian':'asta@demo.lt', 'tutor':'jonas@demo.lt', 'admin':'admin@demo.lt', 'other':'ieva@demo.lt'}.items():
        def login(role=role, email=email):
            session = Session(args.base)
            session.login(email, password)
            accounts[role] = session
            return True, 'Login confirmed'
        run('login_' + role, login)

    def get_page(role, path):
        status, _, body, url = accounts[role].request(path)
        if status != 200 or '/login' in url:
            raise RuntimeError('Page unavailable')
        return body, Page(body)

    def denied(role, path):
        status, _, _, _ = accounts[role].request(path)
        return status == 403, 'HTTP ' + str(status)

    for role in ('student', 'guardian', 'tutor'):
        run('admin_acl_' + role, lambda role=role: denied(role, '/admin/materials'))
    for role in ('guardian', 'tutor', 'admin'):
        run('assistant_acl_' + role, lambda role=role: denied(role, '/learning/assistant'))
    for path in ('/admin/materials', '/admin/monitoring'):
        run(path, lambda path=path: (bool(get_page('admin', path)[0]), 'Admin page accessible'))

    def recommendations(role):
        _, page = get_page(role, '/ai/recommendations')
        fields = dict(_csrf=page.csrf, subject='Matematika', level='10 klasė', budget='60', minutes='60',
                      needs='Vektoriai, aiškinimas nuo pagrindų, vaizdiniai pavyzdžiai ir praktika.')
        if role == 'guardian':
            fields['studentId'] = page.options['Lukas Kazlauskas']
        status, _, body, _ = accounts[role].form('/ai/recommendations', fields)
        ranked = body.count('Individuali DI rekomendacija')
        return status == 200 and ranked > 0, f'HTTP {status}, AI-ranked cards {ranked}'

    for role in ('student', 'guardian'):
        run('recommendations_' + role, lambda role=role: recommendations(role))

    def progress(role):
        path = '/tutor/progress' if role == 'tutor' else '/learning/progress'
        body, page = get_page(role, path)
        student = page.options.get('Lukas Kazlauskas') if role == 'tutor' else FormPage(body).hidden_student
        if not student:
            raise RuntimeError('Synthetic student absent')
        status, _, result, _ = accounts[role].form(path + '/ai', dict(_csrf=page.csrf, studentId=student))
        generated = FormPage(result).generated
        metrics = 'Faktiniai sistemos skaičiavimai' in result
        return status == 200 and generated is True and metrics, f'HTTP {status}, generated={generated}, metrics={metrics}'

    for role in ('student', 'guardian', 'tutor'):
        run('progress_' + role, lambda role=role: progress(role))

    def assistant(question, expected):
        body, page = get_page('student', '/learning/assistant')
        fields = dict(_csrf=page.csrf, question=question)
        conversation = FormPage(body).conversation
        if conversation:
            fields['conversationId'] = conversation
        status, headers, response, _ = accounts['student'].form('/learning/assistant/ask', fields, {'Accept':'application/json'})
        result = json.loads(response)
        text = result.get('text','')
        sources = result.get('sources',[])
        good = status == 200 and bool(text) and expected(text, sources)
        return good, f'HTTP {status}, citations={len(sources)}, provider={headers.get("X-RAG-Eval-Provider", "not exposed")}'

    run('assistant_grounded', lambda: assistant('Kas yra vektorius ir kaip apskaičiuoti jo ilgį?', lambda t,s: bool(s) and all(x.get('evidence') for x in s)))
    run('assistant_general', lambda: assistant('Kiek yra 2+3?', lambda t,s: '5' in t and not s and 'Bendr' in t))
    print(f'{sum(r["passed"] for r in rows)}/{len(rows)} passed; report: {args.out}')
    return 0 if all(r['passed'] for r in rows) else 1


if __name__ == '__main__':
    raise SystemExit(main())
