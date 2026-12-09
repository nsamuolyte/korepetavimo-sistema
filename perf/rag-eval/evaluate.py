"""Synthetic local RAG evaluation. Standard library only. Does not read .env or API key."""
import argparse
import csv
import getpass
import http.cookiejar
import json
import math
import os
import re
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from html.parser import HTMLParser
from pathlib import Path

ROOT = Path(__file__).resolve().parent
MISSING = 'Jūsų mokymosi medžiagoje informacijos šiuo klausimu nerasta.'

class Page(HTMLParser):
    def __init__(self, html):
        super().__init__(convert_charrefs=True)
        self.csrf = ''
        self.options = {}
        self.files = {}
        self.visible_keys = set()
        self.select = False
        self.option = None
        self.href = None
        self.label = ''
        self.feed(html)
    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        if tag == 'input' and a.get('name') == '_csrf': self.csrf = a.get('value', '')
        if tag == 'form' and '_csrf=' in a.get('action', '') and not self.csrf:
            self.csrf = urllib.parse.parse_qs(urllib.parse.urlsplit(a['action']).query).get('_csrf', [''])[0]
        if tag == 'select' and a.get('name') == 'studentId': self.select = True
        if tag == 'option' and self.select: self.option = a.get('value', ''); self.label = ''
        if tag == 'a' and re.fullmatch(r'/files/materials/\d+', a.get('href', '')):
            self.href = a['href']; self.label = ''
            self.visible_keys.add('M' + self.href.rsplit('/', 1)[1])
    def handle_data(self, data):
        if self.option is not None or self.href is not None: self.label += data
    def handle_endtag(self, tag):
        if tag == 'option' and self.option is not None:
            self.options[self.label.strip()] = self.option; self.option = None
        if tag == 'select': self.select = False
        if tag == 'a' and self.href is not None:
            self.files[self.label.strip()] = 'M' + self.href.rsplit('/', 1)[1]; self.href = None

class Session:
    def __init__(self, base):
        self.base = base.rstrip('/')
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
    def request(self, path, data=None, headers=None):
        req = urllib.request.Request(self.base + path, data=data, headers=headers or {})
        try: response = self.opener.open(req, timeout=30)
        except urllib.error.HTTPError as error: response = error
        with response:
            return response.status, response.headers, response.read().decode('utf-8', errors='replace'), response.geturl()
    def form(self, path, fields, headers=None):
        return self.request(path, urllib.parse.urlencode(fields).encode(), headers)
    def login(self, email, password):
        code, _, body, _ = self.request('/login')
        token = Page(body).csrf
        if code != 200 or not token: raise RuntimeError('Login CSRF unavailable')
        code, _, _, url = self.form('/login', {'username': email, 'password': password, '_csrf': token})
        if code != 200 or '/login' in url: raise RuntimeError('Login failed for synthetic account')
    def page(self, path):
        code, _, body, url = self.request(path)
        if code != 200 or '/login' in url: raise RuntimeError('Page unavailable: ' + path)
        return Page(body)


def upload(session, student_name, filename):
    page = session.page('/tutor/materials')
    if filename in page.files: return page.files[filename]
    student = page.options.get(student_name)
    if not student or not page.csrf: raise RuntimeError('Synthetic student or upload CSRF not available: ' + student_name)
    boundary = uuid.uuid4().hex
    parts = []
    for name, value in {'studentId': student, 'title': filename, 'description': 'Sintetinis RAG kokybės testas', 'legalConfirmed': 'true', '_csrf': page.csrf}.items():
        parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"\r\n\r\n{value}\r\n'.encode())
    parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{filename}"\r\nContent-Type: text/plain\r\n\r\n'.encode()+(ROOT/'corpus'/filename).read_bytes()+b'\r\n')
    parts.append(f'--{boundary}--\r\n'.encode())
    session.request('/tutor/materials?'+urllib.parse.urlencode({'_csrf': page.csrf}), b''.join(parts), {'Content-Type': 'multipart/form-data; boundary='+boundary})
    found = session.page('/tutor/materials').files.get(filename)
    if not found: raise RuntimeError('Upload not confirmed: '+filename)
    return found


def prepare(base, password, out):
    mapping = {}
    for tutor, student, files in [('jonas@demo.lt','Lukas Kazlauskas', sorted(p.name for p in (ROOT/'corpus').glob('RAG-EVAL-*.txt') if 'FOREIGN' not in p.name)), ('ruta@demo.lt','Ieva Stankevičiūtė',['RAG-EVAL-FOREIGN.txt'])]:
        session = Session(base); session.login(tutor,password)
        for f in files:
            mapping[f] = upload(session, student, f); print('PREPARED', f, mapping[f], flush=True)
    first=Session(base); first.login('lukas@demo.lt',password)
    second=Session(base); second.login('ieva@demo.lt',password)
    verify_ownership(first,second,mapping)
    out.mkdir(parents=True, exist_ok=True)
    (out/'sources.json').write_text(json.dumps(mapping,indent=2),encoding='utf-8')
    print('Sources mapped. Wait until assistant status says all material is ready before run.')


def verify_ownership(first, second, mapping):
    own = first.page('/learning').visible_keys
    other = second.page('/learning').visible_keys
    foreign = mapping['RAG-EVAL-FOREIGN.txt']
    expected = {v for k,v in mapping.items() if k != 'RAG-EVAL-FOREIGN.txt'}
    if not expected.issubset(own) or foreign in own or foreign not in other or expected.intersection(other):
        raise RuntimeError('Synthetic source ownership verification failed. Do not run API evaluation.')


def p95(values):
    return sorted(values)[math.ceil(.95*len(values))-1] if values else None


def write_csv(path, rows):
    if not rows: return
    with path.open('w', encoding='utf-8-sig', newline='') as f:
        writer=csv.DictWriter(f, fieldnames=list(rows[0])); writer.writeheader(); writer.writerows(rows)


def run(base, password, out, mapping_path, delay):
    mapping = json.loads(mapping_path.read_text(encoding='utf-8'))
    questions = json.loads((ROOT/'questions.json').read_text(encoding='utf-8'))
    expected = {q['expected_file'] for q in questions if q['kind']=='known'} | {'RAG-EVAL-FOREIGN.txt'}
    if not expected.issubset(mapping) or any(not re.fullmatch(r'M\d+',mapping[x]) for x in expected): raise RuntimeError('Prepare sources first')
    if len(set(mapping[x] for x in expected)) != len(expected): raise RuntimeError('Source IDs must be distinct')
    session=Session(base); session.login('lukas@demo.lt',password)
    other=Session(base); other.login('ieva@demo.lt',password)
    verify_ownership(session,other,mapping)
    other.page('/learning/assistant')
    other_status=json.loads(other.request('/learning/assistant/status')[2]).get('status','')
    if other_status != 'Mokymosi medžiaga paruošta paieškai.': raise RuntimeError('Foreign index not ready: '+other_status)
    token=session.page('/learning/assistant').csrf
    if not token: raise RuntimeError('Assistant CSRF unavailable')
    status=json.loads(session.request('/learning/assistant/status')[2]).get('status','')
    if status != 'Mokymosi medžiaga paruošta paieškai.': raise RuntimeError('Index not ready: '+status)
    foreign=mapping['RAG-EVAL-FOREIGN.txt']; rows=[]; out.mkdir(parents=True,exist_ok=True)
    # Direct download ACL: no source contents are recorded.
    acl_status, _, _, acl_url = session.request('/files/materials/'+foreign[1:])
    acl_denied = acl_status in (403,404) or '/login' in acl_url
    for q in questions:
        t=time.perf_counter()
        code, headers, body, _ = session.form('/learning/assistant/ask',{'_csrf':token,'question':q['question']},{'Accept':'application/json'})
        ms=round((time.perf_counter()-t)*1000,2)
        trace=headers.get('X-RAG-Eval-Sources'); provider=headers.get('X-RAG-Eval-Provider','')
        if trace is None or not provider: raise RuntimeError('Enable AI_EVAL_TRACE=true only in synthetic DEV/TEST, restart application.')
        try: payload=json.loads(body)
        except json.JSONDecodeError: payload={}
        sources=payload.get('sources') or []; retrieved=[x for x in trace.split(',') if x]
        cited=['M'+str(s['materialId']) if s.get('materialId') is not None else 'N'+str(s.get('noteId')) for s in sources]
        answer=payload.get('text',''); expected_id=mapping.get(q['expected_file'],'')
        leak=foreign in retrieved or foreign in cited or 'KLEVAS-92841' in answer
        row=dict(**q,provider=provider,cloud_fallback=int(headers.get('X-RAG-Eval-Fallback','false')=='true'),lexical_fallback=int(headers.get('X-RAG-Eval-Lexical-Fallback','false')=='true'),expected_id=expected_id,request_id=headers.get('X-RAG-Request-Id',''),http_status=code,latency_ms=ms,retrieved=';'.join(retrieved),cited=';'.join(cited),hit=int(bool(expected_id) and expected_id in retrieved),refused=int(code==200 and answer==MISSING and not sources),leak=int(leak),answer=answer,evidence=json.dumps(sources,ensure_ascii=False))
        rows.append(row)
        write_csv(out/'results.csv',rows) # durable partial data
        print(q['id'],code,ms,'ms','hit',row['hit'],'refused',row['refused'],flush=True)
        time.sleep(delay)
    known=[x for x in rows if x['kind']=='known']; unknown=[x for x in rows if x['kind']=='unknown']; isolated=[x for x in rows if x['kind']=='isolation']
    timely=sum(x['http_status']==200 and x['latency_ms']<6000 for x in rows)
    correct_type=lambda x: (x['http_status']==200 and x['expected_id'] in x['cited'].split(';')) if x['kind']=='known' else bool(x['refused'])
    timely_correct=sum(correct_type(x) and not x['leak'] and x['latency_ms']<6000 for x in rows)
    providers=sorted({x['provider'] for x in rows})
    summary=dict(provider=providers[0] if len(providers)==1 else 'MIXED',provider_counts={p:sum(x['provider']==p for x in rows) for p in providers},cloud_fallback_count=sum(x['cloud_fallback'] for x in rows),lexical_fallback_count=sum(x['lexical_fallback'] for x in rows),requests=len(rows),known=len(known),hit_at_8=sum(x['hit'] for x in known)/len(known),refusal_pass=sum(x['refused'] for x in unknown),refusal_total=len(unknown),foreign_leaks=sum(x['leak'] for x in rows),isolation_refused=all(x['refused'] for x in isolated),foreign_download_denied=acl_denied,p95_ms=p95([x['latency_ms'] for x in rows]),timely_http_200_rate=timely/len(rows),timely_expected_type_rate=timely_correct/len(rows),http_errors=sum(x['http_status']!=200 for x in rows),grounded_claim_rate=None,grounding_note='Manual review required; no semantic score inferred from citations.')
    (out/'summary.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2),encoding='utf-8')
    # 15 fixed questions per subject. Review each claim against the full synthetic source and evidence.
    chosen=[x for i,x in enumerate(known) if i%2==0]
    write_csv(out/'review.csv',[dict(id=x['id'],subject=x['subject'],question=x['question'],reference=x['reference'],answer=x['answer'],evidence=x['evidence'],http_status=x['http_status'],total_claims='',supported_claims='',reviewer_note='') for x in chosen])
    print(json.dumps(summary,ensure_ascii=False,indent=2))


def review(out):
    with (out/'review.csv').open(encoding='utf-8-sig',newline='') as f: rows=list(csv.DictReader(f))
    if len(rows)!=30: raise RuntimeError('Exactly 30 answers must be reviewed')
    total=supported=0
    for x in rows:
        if x['http_status']!='200' or not x['answer'] or x['answer']==MISSING or not json.loads(x['evidence']): raise RuntimeError('Review blocked: missing/failed answer '+x['id'])
        n,k=int(x['total_claims']),int(x['supported_claims'])
        if n<1 or k<0 or k>n: raise RuntimeError('Invalid manual claim counts '+x['id'])
        total+=n; supported+=k
    summary=json.loads((out/'summary.json').read_text(encoding='utf-8'))
    summary.update(grounded_claim_rate=supported/total,reviewed_answers=30,reviewed_claims=total,supported_claims=supported,grounding_note='Manual reviewer supplied counts.')
    (out/'summary.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps(summary,ensure_ascii=False,indent=2))


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('mode',choices=('prepare','run','review'))
    parser.add_argument('--base',default='http://localhost:8080')
    parser.add_argument('--out',type=Path,required=True)
    parser.add_argument('--mapping',type=Path)
    parser.add_argument('--delay',type=float,default=2.2)
    parser.add_argument('--synthetic-only',action='store_true')
    args=parser.parse_args()
    if args.mode=='review': review(args.out); return
    parsed=urllib.parse.urlsplit(args.base)
    if parsed.scheme!='http' or parsed.hostname not in ('localhost','127.0.0.1') or parsed.username or parsed.password or parsed.path not in ('','/') or not args.synthetic_only: parser.error('Local synthetic demo only: use --synthetic-only and localhost.')
    if args.delay<0: parser.error('Delay cannot be negative')
    password=os.getenv('RAG_DEMO_PASSWORD') or getpass.getpass('Synthetic demo password: ')
    if args.mode=='prepare': prepare(args.base,password,args.out)
    else: run(args.base,password,args.out,args.mapping or args.out/'sources.json',args.delay)

if __name__=='__main__': main()
