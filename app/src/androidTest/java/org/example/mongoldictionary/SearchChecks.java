package org.example.mongoldictionary;
import org.json.JSONObject;
public final class SearchChecks {
 static void check(boolean value){if(!value)throw new AssertionError("search rule failed");}
 public static void run()throws Exception{
  JSONObject optional=new JSONObject().put("transliteration","ide(n)");
  for(String query:new String[]{"ide","iden","ide(n)"})check(SearchRules.matches(optional,query,2,1,false,false));
  for(String query:new String[]{"id","ide(nn)","IDEN","idenn"})check(!SearchRules.matches(optional,query,2,1,false,false));
  check(!SearchRules.matches(new JSONObject().put("definition","ide(n)"),"iden",4,1,false,false));
  check(!SearchRules.matches(new JSONObject().put("transliteration","ide(r)"),"ider",2,1,false,false));

  check(PronunciationDisplay.format("box").equals("[box]"));
  check(PronunciationDisplay.format("[box]").equals("[box]"));
  check(PronunciationDisplay.format("/ʊː/ · /uː/").equals("[ʊː], [uː]"));
  check(PronunciationDisplay.format("").isEmpty());

  check(VerticalTextView.tokens("ᠲᠠ \u200dᠤᠤ?").contains("\u200dᠤᠤ?"));

  JSONObject particle=new JSONObject().put("transliteration","-uu / -UU");
  for(String q:new String[]{"uu","-uu","\u2011uu","UU","-UU","\u2011UU"})check(SearchRules.matches(particle,q,2,1,false,false));
  check(!SearchRules.matches(particle,"uU",2,1,false,false));
  JSONObject nnbspParticle=new JSONObject().put("mongolian","\u202fᠤᠤ").put("transliteration","uu / UU");
  check(SearchRules.matches(nnbspParticle,"\u202fᠤᠤ",1,1,false,false));
  check(!SearchRules.matches(nnbspParticle,"ᠤᠤ",1,1,false,false));
  check(SearchRules.matches(nnbspParticle,"ᠤᠤ",1,3,false,false));
  JSONObject ordinal=new JSONObject().put("transliteration","-duGar / -dUger").put("pronunciation_extra","-дугаар\nдугаар\n-дүгээр\nдүгээр");
  for(String q:new String[]{"-dUger","\u2011dUger","dUger","-duGar","\u2011duGar","duGar","\u2011дүгээр"})check(SearchRules.matches(ordinal,q,0,0,false,true));
  check(!SearchRules.matches(new JSONObject().put("transliteration","uu"),"UU",2,1,false,false));
  check(SearchRules.matches(new JSONObject().put("transliteration","aci/2"),"aci/2",2,1,false,false));
  check(SearchRules.matches(new JSONObject().put("transliteration","aci/2"),"aci",2,1,false,false));
  JSONObject boro=new JSONObject().put("transliteration","boro /1");
  check(SearchRules.matches(boro,"boro",2,1,false,false));
  check(SearchRules.matches(boro,"boro /1",2,1,false,false));
  JSONObject qori=new JSONObject().put("transliteration","qori(n) /1");
  for(String q:new String[]{"qori","qorin","qori(n)","qori(n) /1"})check(SearchRules.matches(qori,q,2,1,false,false));

  JSONObject r=new JSONObject().put("mongolian","ᠬᠡᠷᠡᠭ\u202fᠢᠶᠡᠨ").put("transliteration","kereg bolqu").put("pronunciation_extra","хэрэг\nөөр").put("definition","发生事情");
  String[][] pairs={{"morin","murin"},{"kOl","gUl"},{"kereg","gereg"},{"tala","dala"}};
  for(String[] pair:pairs)for(int direction=0;direction<2;direction++){
   JSONObject item=new JSONObject().put("transliteration",pair[direction]);
   for(int mode=0;mode<4;mode++)check(SearchRules.matches(item,pair[1-direction],2,mode,false,true));
   check(!SearchRules.matches(item,pair[1-direction],2,1,false,false));
  }
  JSONObject head=new JSONObject().put("transliteration","aba eba-a");
  check(!SearchRules.matches(head,"eba eba-a",2,1,false,true));
  check(!SearchRules.matches(head,"aba aba-a",2,1,false,true));
  check(!SearchRules.matches(head,"aba eba-e",2,1,false,true));
  check(!SearchRules.matches(head,"be",2,3,false,true));
  for(String[] pair:new String[][]{{"na","ne"},{"mal","mel"},{"kereg","kerag"},{"aba","abe"}})
   for(int direction=0;direction<2;direction++)for(int mode=0;mode<4;mode++)
    check(!SearchRules.matches(new JSONObject().put("transliteration",pair[direction]),pair[1-direction],2,mode,false,true));
  check(!SearchRules.matches(new JSONObject().put("definition","morin"),"murin",4,1,false,true));
  check(!SearchRules.matches(new JSONObject().put("transliteration","O"),"u",2,1,false,true));
  check(SearchRules.matches(new JSONObject().put("transliteration","O"),"u",2,1,true,true));
  check(!SearchRules.matches(r,"",0,3,false));
  check(SearchRules.matches(r,"kereg",2,0,false));check(!SearchRules.matches(r,"kereg",2,1,false));
  check(SearchRules.matches(r,"bolqu",2,2,false));check(SearchRules.matches(r,"reg bol",2,3,false));
  check(!SearchRules.matches(r,"KEREG",2,0,false));check(SearchRules.matches(r,"KEREG",2,0,true));
  check(!SearchRules.matches(r,"kereg",1,3,true));check(SearchRules.matches(r,"өөр",3,1,false));
  check(SearchRules.matches(r,"ХЭРЭГ",0,1,false,true,true));
  check(SearchRules.matches(r,"ХЭРЭГ",3,1,false,false,true));
  check(!SearchRules.matches(new JSONObject().put("transliteration","mongGol"),"monggol",0,1,false,true,true));
  check(!SearchRules.matches(r,"ᠬᠡᠷᠡᠭ ᠢᠶᠡᠨ",1,1,false));
  check(SearchRules.matches(new JSONObject().put("mongolian","ᠹᠷᠣᠨᠲ"),"ᠹᠷᠣᠨᠲ\u180b",1,1,false));
  check(SearchRules.matches(new JSONObject().put("mongolian","ᠨᠠᠢ\u180dᠮᠠᠨ"),"ᠨᠠᠢᠮᠠᠨ",1,1,false));
  check(SearchRules.matches(new JSONObject().put("mongolian","ᠥ"),"ᠥ\u180c",1,1,false));

  // Example-sentence search parity: resolved_definition drops stale replaced text, transliteration matches examples, and scope=1 contains finds Mongolian examples.
  JSONObject ex=new JSONObject()
      .put("mongolian","ᠬᠦᠴᠦ(᠊ᠨ)")
      .put("transliteration","kUcU(n)")
      .put("definition","①力：ᠪᠦᠯᠬᠦᠮᠳᠡᠯ ᠪᠣᠯ ᠬᠦᠴᠦ ᠶᠤᠮ 团结就是力量")
      .put("resolved_definition","①力：ᠮᠥᠩᠬᠡ ᠲᠩᠷᠢ\u202fᠶᠢᠨ ᠬᠦᠴᠦᠨ\u202fᠳᠦᠷ 长生天气力里");
  check(!SearchRules.matches(ex,"团结就是力量",0,3,false,true));
  check(SearchRules.matches(ex,"长生天气力里",0,3,false,true));
  check(SearchRules.matches(ex,"mOngke tngri",0,3,false,true));
  check(SearchRules.matches(ex,"kUcUn-dUr",2,3,false,true));
  check(SearchRules.matches(ex,"tngri yin",0,3,false,true));
  check(SearchRules.matches(ex,"ᠲᠩᠷᠢ ᠶᠢᠨ",1,3,false,false));
  String exDef=ex.optString("resolved_definition");
  int[] mLat=SearchRules.findDefinitionMatch(exDef,"kUcUn-dUr",2,false,true);
  check(mLat!=null&&exDef.substring(mLat[0],mLat[1]).equals("ᠬᠦᠴᠦᠨ\u202fᠳᠦᠷ"));
  int[] mZh=SearchRules.findDefinitionMatch(exDef,"长生天气力里",0,false,true);
  check(mZh!=null&&exDef.substring(mZh[0],mZh[1]).equals("长生天气力里"));
  int[] mMon=SearchRules.findDefinitionMatch(exDef,"ᠲᠩᠷᠢ ᠶᠢᠨ",1,false,false);
  check(mMon!=null&&exDef.substring(mMon[0],mMon[1]).equals("ᠲᠩᠷᠢ\u202fᠶᠢᠨ"));

  check(SearchRules.matches(new JSONObject().put("transliteration","aU'To'"),"aüto",2,1,false,false));
  check(SearchRules.matches(new JSONObject().put("transliteration","anaTomi"),"anatomi",2,1,false,false));
  check(SearchRules.matches(new JSONObject().put("transliteration","lEKCi"),"lēkci",2,1,false,false));
  check(SearchRules.matches(new JSONObject().put("transliteration","cen_e"),"cene",2,1,false,false));
  check(SearchRules.matches(new JSONObject().put("transliteration","la / le"),"la",2,1,false,false));
  check(SearchRules.matches(new JSONObject().put("transliteration","la / le"),"le",2,1,false,false));
  check(SearchRules.matches(new JSONObject().put("transliteration","la～le"),"la",2,1,false,false));
  check(SearchRules.matches(new JSONObject().put("mongolian","᠊ᠳᠤᠭᠠᠷ / ᠊ᠳᠦᠭᠡᠷ"),"᠊ᠳᠤᠭᠠᠷ",1,1,false,false));
  check(SearchRules.matches(new JSONObject().put("pronunciation_extra","хэрэгцээ(н)"),"хэрэгцээн",3,1,false,false));
  check(SearchRules.matches(new JSONObject().put("pronunciation_extra","морь(морин)"),"морин",3,1,false,false));
 }
}
