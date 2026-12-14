import unittest
from resolve_references import audit
from urllib.parse import quote

def row(id,word,definition,target=None):
 return dict(id=id,mongolian=word,transliteration=id,definition=definition,references=[] if target is None else ['http://hkuri.cneas.tohoku.ac.jp/p01/mongol/list?groupId=12&dicId=7&keyword='+quote(target)])
class ReferenceTests(unittest.TestCase):
 def test_chain(self):
  resolved,_=audit([row('a','甲','⇒ 乙','乙'),row('b','乙','→ 丙','丙'),row('c','丙','〔名〕解释。')]);self.assertEqual(len(resolved),2);self.assertEqual(resolved[0]['target_id'],'c')
 def test_ambiguous_and_cycle(self):
  resolved,issues=audit([row('a','甲','⇒ 乙','乙'),row('b','乙','解释一'),row('c','乙','解释二')]);self.assertFalse(resolved);self.assertEqual(issues[0]['reason'],'ambiguous_target')
  self.assertFalse(audit([row('a','甲','⇒ 乙','乙'),row('b','乙','⇒ 甲','甲')])[0])
 def test_additional_text(self):
  self.assertFalse(audit([row('a','甲','⇒ 乙，另有含义','乙'),row('b','乙','解释')])[0])
 def test_pos_equals_homonym_and_senses(self):
  rows=[
   dict(id='src1',mongolian='ᠠᠢᠬᠤ',transliteration='aiqu',definition='〔不及〕 ＝ ᠠᠶᠤᠬᠤ (82)',source_page='3a',references=[]),
   dict(id='tgt1',mongolian='ᠠᠶᠤᠬᠤ',transliteration='ayuqu',definition='〔不及〕害怕，畏惧。',source_page='82a',references=[]),
   dict(id='src2',mongolian='ᠠᠪᠠᠢ ᠠᠬᠠᠢ',transliteration='abai aqai',definition='＝ ᠠᠪᠠᠢ /1 ① (本段:17b)',source_page='17b',references=[]),
   dict(id='tgt2a',mongolian='ᠠᠪᠠᠢ',transliteration='abai /1',definition='〔名〕①哥哥 ②长辈。',source_page='17b',references=[]),
   dict(id='tgt2b',mongolian='ᠠᠪᠠᠢ',transliteration='abai /2',definition='〔感〕哎呀。',source_page='17c',references=[]),
   dict(id='src3',mongolian='ᠠᠭᠲᠠ',transliteration='aGta(n) /1',definition='⇒ ᠠᠭᠲᠠ(᠊ᠨ)',source_page='38a',references=[]),
   dict(id='tgt3a',mongolian='ᠠᠭᠲᠠ(᠊ᠨ)',transliteration='aGta(n) /1',definition='〔名〕骟马。',source_page='38a',references=[]),
   dict(id='tgt3b',mongolian='ᠠᠭᠲᠠ(᠊ᠨ)',transliteration='aGta(n) /2',definition='〔名〕鞍鞒孔。',source_page='38b',references=[]),
  ]
  resolved,issues=audit(rows)
  by_id={r['id']:r for r in resolved}
  self.assertEqual(len(issues),0)
  self.assertEqual(by_id['src1']['target_id'],'tgt1')
  self.assertEqual(by_id['src2']['target_id'],'tgt2a')
  self.assertEqual(by_id['src2']['note'],'①')
  self.assertEqual(by_id['src2']['resolved_definition'],'〔名〕（同 ᠠᠪᠠᠢ）哥哥。')
  self.assertEqual(by_id['src3']['target_id'],'tgt3a')
 def test_inline_expansion(self):
  rows=[
   dict(id='src',mongolian='ᠮᠣᠷᠢ ᠤᠶᠠᠬᠤ',transliteration='mori uyaqu',definition='①拴马 ② ＝ ᠮᠣᠷᠢ ᠰᠣᠢᠬᠤ (本段:828c)',source_page='828c',references=[]),
   dict(id='tgt',mongolian='ᠮᠣᠷᠢ ᠰᠣᠢᠬᠤ',transliteration='mori soiqu',definition='(赛马前)吊马。',source_page='828c',references=[]),
  ]
  resolved,issues=audit(rows)
  self.assertEqual(len(issues),0)
  self.assertEqual(len(resolved),1)
  self.assertEqual(resolved[0]['resolved_definition'],'①拴马 ②（同 ᠮᠣᠷᠢ ᠰᠣᠢᠬᠤ）(赛马前)吊马。')
if __name__=='__main__':unittest.main()
