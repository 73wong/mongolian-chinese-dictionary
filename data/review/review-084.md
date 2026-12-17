# Review 084–086: Tail Cyrillic Coverage Push (95.21% → 96%+)

- **Batch 084** (`cyrillic-084.json`): **54** Toli/Wiki/Kaikki-attested tail case-marked phrases.
- **Batch 085** (`cyrillic-085.json`): **171** eye-audited non-case phrases (expanded aliases & derivational forms).
- **Batch 086** (`cyrillic-086.json`): **276** eye-audited rule-declined case-marked phrases with 100% Khalkha orthography verification.
- **Total landed**: **+501** entries (`cyrillic-additions.json` → **24388**).

## Quality & Orthography Highlights
- Fixed upstream Inner Mongolian single-word spellings in phrases (`хүмүүжих/хүмүүжүүлэх`, `эсхүл`, `бордон`, `цацралт`, `хятадч эрдэмтэд`, `орилон`, `шастир`, `бодисч`, `хантааз`, `хашхирах`).
- Verified Khalkha lexical & declension norms against local Toli/Wiki/Kaikki corpus (`Мао тэргүүлэгчийн`, `хөврөлийн`, `заламгайн`, `тэнгисийн`, `исэл`, `гэрчилгээний`, `тариаланг`, `бусдад`, `үзэгчдэд`, `өмчинд`, `дурандаа`, `сүүжиндээ`, `ердөө`, `ерөөс`, `сэрүүнээр`, `завшаанаар`, `үржихийг`, `холбохын`, `тамхины`, `Америкийг`, `логикийн`, `моралийн`, `Еврейн`, `Шинжааны Уйгурын`, `Ниншягийн`, `Цайдамын`, `Сичуаны`, `цэг`, `судалгаа`, `ухралт`, `үгүйсгэлийн`, `мэдэшгүйн`, `хоорондох`, `хойгуурх`, `далай дахь`, `уулын орой дахь`, `өргөдөл`, `хүүхэлдэй`, `тольт`, `тэнхлэг`, `шийдмийн`, `бэлнийг`, `бодоогийн`, `бодлогын`, `олзворын`, `хонжворын`, `түйтгэрийн`).
- Enforced official identical-consonant vowel retention rule (`колоничлолын`, `үйлдвэрлэлээс`, `үргэлжлэлийн`, `хориглолын`, `өмчлөлийн`, `томилолын`, `хөхүүлэлийн`, `эцэгчлэлийн`, `эхчлэлийн`, `хүчирхэглэлийн`, `гурвалжлалын`).
- Strictly excluded Chinese loanwords, expressive/onomatopoeic reduplications, `tuGurun` (peach), `kOlOsOn` (hired/sweat ambiguity), standalone `үгүйтэн`, and rare dialectal compounds.
