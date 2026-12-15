# 录音听审记录 · 2026-12-16

对 [自动筛查清单](audio.csv) 中关联现行词条的 46 个文件做了听辨。听审采用单声道 16 kHz 副本，削波检测采用原采样率。未改动录音或关联。

- 优先复核 **bur 与 bUr～bOr**。两个词头共用同一个短促单音节，听起来接近 bor。词库标注分别为 bʊr 和 bur～bor。请对照原始音频与方言核对元音，不能仅凭拼写判错。
- 另外四组共用录音包括两组 dang、San si 与 Sansi、aiqu 与 ayuqu。听到的单词与各组共同标注大体相符，没有明显串词。
- 33 个切边候选中，一批 a 开头的词起音很紧，仍可听出音节。建议优先复听表中 trailing_ms 最短的三条，特别是末尾擦音、塞擦音。未确认整音节丢失。
- 8 个峰值候选均能听清主体读音，部分辅音瞬态突出。削波比例最高约 0.37%，暂不据此判为严重爆音。
- 未听辨其余未触发规则的文件。内容错配仍可能存在。两份未引用文件单列保存，不建议删除。


## 复听索引

以下链接指向本地原始文件，需先恢复词库数据。表内按同录音不同词头、削波比例从高到低、首尾最短留白从小到大分组排列。

| 听审项 | 词头 | 转写及原音频 | 峰值帧占比 | 前 / 后留白（毫秒） |
| --- | --- | --- | ---: | ---: |
| 共用 | ᠱᠠᠨ ᠰᠢ ／ ᠱᠠᠨᠰᠢ | [San si ／ Sansi](../../app/src/main/assets/audio/8d30ab7fc2211be41935853c61f1a5e4cb993054c2c4d61b1858e32f5f8f7eb6.mp3) | 0.000% | 427.7 / 587.7 |
| 共用 | ᠳᠠᠩ ／ ᠳ᠋ᠠᠩ | [dang /3 ／ Dang /1](../../app/src/main/assets/audio/b2694f733f99b159adce59f1287bc9b03fe83caadbb0b865cfd43c0ed825823a.mp3) | 0.000% | 430.0 / 673.5 |
| 共用 | ᠪᠤᠷ ／ ᠪᠦᠷ | [bur ／ bUr～bOr](../../app/src/main/assets/audio/37e43d3b1c00801eaf19cfef5febb4630a90dca8c74f6aaba3eda5361d16e8a5.mp3) | 0.000% | 620.3 / 493.1 |
| 共用 | ᠠᠢᠬᠤ ／ ᠠᠶᠤᠬᠤ | [aiqu ／ ayuqu](../../app/src/main/assets/audio/8edd7f3831828c013b882311c9c7f893c54753afc6051b6848fd2f6d08eb686e.mp3) | 0.000% | 564.3 / 604.3 |
| 共用 | ᠳᠠᠩ ／ ᠳ᠋ᠠᠩ | [dang /4 ／ Dang /2](../../app/src/main/assets/audio/18e3c636803d8064ceaaf72347248a13660646788cf3244d349516ddab2b32ba.mp3) | 0.000% | 577.7 / 619.6 |
| 削波 | ᠲᠣᠯᠬᠢ | [tolki](../../app/src/main/assets/audio/b547ac66c66b74008da68318b0ea5e46ef03063a9995aeab69193c15edefdcd3.mp3) | 0.374% | 745.2 / 754.4 |
| 削波 | ᠬᠣᠣᠷᠠᠲᠤ | [qooratu](../../app/src/main/assets/audio/98d9ff4adb2b39ff1edd731a3595894e0be43646c51d19ed09e1837a1a432742.mp3) | 0.324% | 741.4 / 677.8 |
| 削波 | ᠬᠣᠣᠷᠲᠤ | [qoortu](../../app/src/main/assets/audio/cb117d3e2f73d4da7bf3959f9c7775a346ce7f09d6e9bd9bb91bf4f870424b00.mp3) | 0.309% | 180.4 / 719.4 |
| 削波 | ᠭᠤᠳᠤ | [Gudu](../../app/src/main/assets/audio/a506acea4d06f5f8ee0888f116d47362067896c3a022cccdd5167616eef0d49c.mp3) | 0.254% | 802.2 / 772.3 |
| 削波 | ᠰᠠᠪᠰᠠᠯᠭᠠᠯᠠᠬᠤ | [sabsalGalaqu](../../app/src/main/assets/audio/a9fadea00869e60bb65cc84960774641315f5a8a90c7392e18a520e9641a5d38.mp3) | 0.172% | 657.3 / 622.4 |
| 削波 | ᠴᠢᠰᠤᠲᠤ | [cisutu](../../app/src/main/assets/audio/7f1645ef7e382f2c3fd52e901ec89d077704290b8dcde5fb94efb41bfe3349f6.mp3) | 0.122% | 707.5 / 658.3 |
| 削波 | ᠬᠠᠳᠤᠬᠤ | [qaduqu](../../app/src/main/assets/audio/bfa96f982513b650d9dcb3bb0b8bd65e8bec7c257c15c77d4821a718ab348d5a.mp3) | 0.114% | 564.9 / 539.0 |
| 削波 | ᠠᠪᠰᠠ(᠊ᠨ) | [absa(n)](../../app/src/main/assets/audio/141499665acd22b77ba4b5261d90d602632c49fa49701915c1bec2602787f130.mp3) | 0.101% | 311.8 / 381.1 |
| 切边 | ᠭᠦᠢᠴᠡᠳᠬᠡᠰᠢ | [gUicedkesi](../../app/src/main/assets/audio/65031b2ed896bd87ba37af3611c6111c2b772c6992feb9f3464f08a0b29cd1fb.mp3) | 0.000% | 1.0 / 775.1 |
| 切边 | ᠯᠠ | [la /3](../../app/src/main/assets/audio/e16b1bf4746ef302185413906aefaa80461fd295a7f917439256d0d006f4eaa1.mp3) | 0.000% | 14.3 / 727.8 |
| 切边 | ᠬᠠᠨᠢᠰᠠᠭ | [qanisaG](../../app/src/main/assets/audio/4abdfb96a217054215cd1ccfe8d0709e70898a059d81705caf1aea848a363891.mp3) | 0.000% | 21.0 / 770.0 |
| 切边 | ᠠᠪᠠᠤ | [abau](../../app/src/main/assets/audio/13910c3b850e44e94c229ef48b76511e313386e9ab037ab3a5f21572ec7c03a7.mp3) | 0.000% | 23.3 / 83.8 |
| 切边 | ᠤᠯᠠᠯᠵᠢᠭᠠᠨ᠎ᠠ | [ulaljiGan_a](../../app/src/main/assets/audio/3eee2be15dfc1cd03921ac5450fdfee22e65b0270505c8b58ff461ebb435ade2.mp3) | 0.000% | 401.9 / 23.4 |
| 切边 | ᠠᠪᠠᠭ᠎ᠠ | [abaG_a /1](../../app/src/main/assets/audio/b69d0007e13a34fe54fb2e85088b9de964a8284853147f96f33e8e72e7e4c1e9.mp3) | 0.000% | 24.2 / 183.5 |
| 切边 | ᠠᠪᠤᠴᠠᠯᠳᠤᠬᠤ | [abucalduqu](../../app/src/main/assets/audio/25777c43fdbf9696ae7aaa95965f59decf9a4c698560a22d0744f00ce149e6cd.mp3) | 0.000% | 24.9 / 528.0 |
| 切边 | ᠠᠪᠤᠷᠠᠮᠠᠬᠠᠢ | [aburamaqai](../../app/src/main/assets/audio/bc260c8c551d74ee770905d0d26da36907c9c6e46a1d621c9efb1c3d6c019969.mp3) | 0.000% | 25.1 / 506.2 |
| 切边 | ᠠᠪ | [ab /1](../../app/src/main/assets/audio/2ac35a865953166b2f2577056698c6adf77a7e1b4153dd19ece57b51926054da.mp3) | 0.000% | 30.4 / 80.3 |
| 切边 | ᠠᠪᠤᠷᠠᠯᠳᠠᠬᠤ | [aburaldaqu](../../app/src/main/assets/audio/d1d1bd7c504d242ddd6d9858b19cd04637eaf4bd4675bf51ff45e53627b205d6.mp3) | 0.000% | 30.5 / 498.4 |
| 切边 | ᠰᠤᠮᠠᠷᠠᠨᠽᠠ | [sumaranza](../../app/src/main/assets/audio/eae9a6152232858839c793016b0cf688e761522126098932ffe8c230f5e910bc.mp3) | 0.000% | 30.6 / 518.8 |
| 切边 | ᠠᠨᠳᠠᠢ | [andai](../../app/src/main/assets/audio/aa30e16452cb5f2ed4147e0646a132040102c98ed0cd4363484f44ce431f6dca.mp3) | 0.000% | 31.4 / 145.5 |
| 切边 | ᠠᠪᠠᠭ᠎ᠠ | [abaG_a /2](../../app/src/main/assets/audio/d5922d5c353ac4536e484a7afdf6ace062d5c2443b5f71ab5b6a7596085adff0.mp3) | 0.000% | 31.5 / 172.0 |
| 切边 | ᠠᠨᠳᠤᠭᠤ | [anduGu](../../app/src/main/assets/audio/176f0bee967380162ca57b125b5c8f090ca677bda9f592c66619ff51a275e546.mp3) | 0.000% | 32.0 / 125.2 |
| 切边 | ᠠᠪᠠᠢ | [abai /1](../../app/src/main/assets/audio/9c0d1f655830cb40d0e30499653342729cf16073d10d40a64b5196ad4c63e250.mp3) | 0.000% | 33.7 / 105.5 |
| 切边 | ᠠᠨᠸᠠᠨ | [anwan](../../app/src/main/assets/audio/defb58f391060433532ffc72794f4446a9c8337795389dd50c341be1c7d5a9c3.mp3) | 0.000% | 35.0 / 82.7 |
| 切边 | ᠠᠪᠠᠯᠠᠬᠤ | [abalaqu](../../app/src/main/assets/audio/d5b8c7027cb7f2fdc85ff5a674b1731a1928ee629ca3d83b6dd043c68a9f7811.mp3) | 0.000% | 35.6 / 233.3 |
| 切边 | ᠠᠪᠠᠯᠢ | [abali](../../app/src/main/assets/audio/fb30564b2f1b728bae61c0752b6841ae6e3283b1a955f44ed2cacc52d275c223.mp3) | 0.000% | 36.3 / 172.9 |
| 切边 | ᠠᠭᠳᠤᠰᠬᠢᠬᠦ | [aGduskikU](../../app/src/main/assets/audio/5a5a7a627c9be3c06b197006eed1300ce272fa9efcab1c1f10053ed88290292a.mp3) | 0.000% | 568.5 / 37.8 |
| 切边 | ᠬᠤᠪᠢᠰᠬᠠᠯᠵᠢᠬᠤ | [qubisqaljiqu～qobisqaljiqu](../../app/src/main/assets/audio/0feada601bf2e66977caa2ad2bdd43312540b6515cda992ae3174afb8008d1f0.mp3) | 0.000% | 640.2 / 38.2 |
| 切边 | ᠠᠨᠳᠠᠯᠵᠠᠬᠤ | [andaljaqu](../../app/src/main/assets/audio/f8cbb106b6ea76c23ae8dbd64eb99281d0336d09fe9810109484a4013a847c09.mp3) | 0.000% | 38.3 / 100.4 |
| 切边 | ᠠᠨᠾᠦ᠋ᠢ | [anhU'i](../../app/src/main/assets/audio/9cfaeb8136a2dcf62b7b2c99896bb9b912d3a37c609a3ceecef9f99c6a542186.mp3) | 0.000% | 38.5 / 83.9 |
| 切边 | ᠠᠪ | [ab /2](../../app/src/main/assets/audio/6ac326e584b7f75ea2999262591f44f0ac0a6a2507a668ae0be37dc963cd8f56.mp3) | 0.000% | 40.6 / 75.5 |
| 切边 | ᠠᠨᠳᠠᠭᠤᠯᠬᠤ | [andaGulqu](../../app/src/main/assets/audio/22beb35cb5b15995830338fb0e3337e4958b30138943d0e5c79e71df6d21da24.mp3) | 0.000% | 41.2 / 146.7 |
| 切边 | ᠠᠨᠳᠠ | [anda /2](../../app/src/main/assets/audio/5474157431dfd701d06d439b29cb55b704bc4dd9ae0e83d95512999b83f68d10.mp3) | 0.000% | 41.2 / 104.0 |
| 切边 | ᠠᠪᠠᠢ | [abai /2](../../app/src/main/assets/audio/9782e302eff65d39ff5d199e944e1daa198abeb5dbb761000c3dae48df28df4f.mp3) | 0.000% | 41.6 / 131.7 |
| 切边 | ᠠᠩᠬᠠᠯᠠᠨ | [angqalan](../../app/src/main/assets/audio/3cd4d2c181411eb56733e2fc3e64022d7dd570d09cc08ad8d4bce4d171a68518.mp3) | 0.000% | 41.9 / 128.4 |
| 切边 | ᠠᠩᠬᠠᠷᠤᠮᠵᠢ | [angqarumji](../../app/src/main/assets/audio/00c47cd87e6b7a089884e6e63cda9e92a3a0cacfab5e6443f1d12f3eb302c0cd.mp3) | 0.000% | 42.2 / 201.4 |
| 切边 | ᠠᠨᠵᠤ | [anju](../../app/src/main/assets/audio/4be8e35b20fe3d39a99a9222604775b16291c4219de349b126ff8ce0546d6eaa.mp3) | 0.000% | 42.2 / 98.8 |
| 切边 | ᠠᠪᠠᠭᠠᠯᠳᠠᠢ | [abaGaldai /1](../../app/src/main/assets/audio/e0385c423e00bbe42bb379d6a5b8a7587ab28fc497749628cdd90189a86e7fe3.mp3) | 0.000% | 42.5 / 123.9 |
| 切边 | ᠠᠨᠳᠠᠯᠠᠬᠤ | [andalaqu](../../app/src/main/assets/audio/a303663109a86312518a3057a1952612cb1386e5eb7e2e29781fd4cc77b9c317.mp3) | 0.000% | 43.3 / 214.8 |
| 切边 | ᠠᠨᠳᠠᠯᠠᠢ | [andalai](../../app/src/main/assets/audio/e96d743639a701b6c664f394772d90ba7fbaedcda1de0fffa3858c3328b7e634.mp3) | 0.000% | 44.1 / 99.6 |
| 切边 | ᠠᠩᠭᠠᠭ᠎ᠠ | [angGaG_a](../../app/src/main/assets/audio/3f6f11efa8227a411d117400fbc3b9ac6c35ea269ca99b984ada57af0f3f2839.mp3) | 0.000% | 44.7 / 118.0 |
