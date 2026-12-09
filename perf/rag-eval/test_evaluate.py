import json
import unittest
from collections import Counter
from pathlib import Path
from evaluate import Page, p95

class EvalTest(unittest.TestCase):
    def test_parser(self):
        page=Page('<form action="/tutor/materials?_csrf=abc"><select name="studentId"><option value="12">Lukas Kazlauskas</option></select></form><a href="/files/materials/19">RAG-EVAL-M01.txt</a>')
        self.assertEqual('abc',page.csrf)
        self.assertEqual('12',page.options['Lukas Kazlauskas'])
        self.assertEqual('M19',page.files['RAG-EVAL-M01.txt'])
        self.assertEqual({'M19'},page.visible_keys)
    def test_fixture(self):
        root=Path(__file__).parent
        questions=json.loads((root/'questions.json').read_text(encoding='utf-8'))
        counts=Counter(q['kind'] for q in questions)
        self.assertEqual({'known':60,'unknown':10,'isolation':1},dict(counts))
        subjects=Counter(q['subject'] for q in questions if q['kind']=='known')
        self.assertEqual({'Matematika':30,'Fizika':30},dict(subjects))
        self.assertEqual(71,len({q['id'] for q in questions}))
        for q in questions:
            if q['kind']=='known': self.assertIn(q['reference'],(root/'corpus'/q['expected_file']).read_text(encoding='utf-8'))
    def test_percentile(self):
        self.assertEqual(95,p95(list(range(1,101))))
        self.assertIsNone(p95([]))

if __name__=='__main__': unittest.main()
