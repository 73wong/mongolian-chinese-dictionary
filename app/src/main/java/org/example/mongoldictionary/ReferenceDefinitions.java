package org.example.mongoldictionary;
import android.content.Context;
import android.util.JsonReader;
import android.util.JsonToken;
import org.json.*;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Display overlay only. Original definitions, pronunciation and audio remain unchanged. */
final class ReferenceDefinitions {
 interface AssetOpener { InputStream open(String asset) throws IOException; }
 interface EntryConsumer { void accept(JSONObject entry) throws Exception; }

 static String text(JSONObject row){return row.optString("resolved_definition",row.optString("definition"));}
 static String ipa(JSONObject row){
  String v=row.optString("pronunciation").trim();
  return v.isEmpty()?row.optString("resolved_pronunciation").trim():v;
 }
 static String audioFile(JSONObject row){
  String v=row.optString("audio_file").trim();
  return v.isEmpty()?row.optString("resolved_audio_file").trim():v;
 }

 static void streamArray(Context context,String asset,String trailingError,EntryConsumer consumer)throws Exception {
  streamArray(name->context.getAssets().open(name),asset,trailingError,consumer);
 }

 static void streamArray(AssetOpener assets,String asset,String trailingError,EntryConsumer consumer)throws Exception {
  try(InputStream in=assets.open(asset);
      JsonReader reader=new JsonReader(new InputStreamReader(in,StandardCharsets.UTF_8))){
   reader.beginArray();
   while(reader.hasNext()){
    Object value=DictionaryStore.readValue(reader);
    if(!(value instanceof JSONObject))throw new IOException("Invalid "+asset+" entry");
    consumer.accept((JSONObject)value);
   }
   reader.endArray();
   if(reader.peek()!=JsonToken.END_DOCUMENT)throw new IOException(trailingError);
  }
 }

 static void apply(Context context,List<JSONObject> rows)throws Exception {
  apply(name->context.getAssets().open(name),rows);
 }

 static void apply(AssetOpener assets,List<JSONObject> rows)throws Exception {
  Set<String> ids=new HashSet<>(),heads=new HashSet<>();
  for(JSONObject row:rows){ids.add(row.optString("id"));heads.add(row.optString("mongolian")+"\u0001"+row.optString("transliteration"));}
  streamArray(assets,"supplemental-entries.json","Trailing supplemental data",row->{
   String head=row.optString("mongolian")+"\u0001"+row.optString("transliteration");
   if(!ids.contains(row.optString("id"))&&!heads.contains(head)){rows.add(row);ids.add(row.optString("id"));heads.add(head);}
  });

  Map<String,JSONObject> byId=new HashMap<>(rows.size()*2);
  for(JSONObject row:rows){
   row.remove("resolved_definition");row.remove("resolved_pronunciation");row.remove("resolved_audio_file");
   row.remove("definition_reference");row.remove("definition_reference_id");row.remove("definition_reference_note");
   byId.put(row.optString("id"),row);
  }

  streamArray(assets,"pronunciation-corrections.json","Trailing pronunciation data",c->{
   JSONObject row=byId.get(c.getString("id"));
   if(row!=null&&row.optString("transliteration").equals(c.getString("transliteration"))&&row.optString("pronunciation").equals(c.getString("from"))){
    row.put("pronunciation",c.getString("to"));
   }
  });

  // Spelling overlays may be keyed to the pre-correction transcription.
  Map<String,String> priorTranscriptions=new HashMap<>();
  streamArray(assets,"headword-corrections.json","Trailing headword correction data",c->{
   JSONObject row=byId.get(c.getString("id"));
   if(row!=null&&row.optString("mongolian").equals(c.getString("original_mongolian"))&&row.optString("transliteration").equals(c.getString("original_transliteration"))){
    row.put("mongolian",c.getString("mongolian"));row.put("transliteration",c.getString("transliteration"));
   }
   // Imported snapshots may already have the corrected headword but obsolete search aliases.
   if(row!=null&&row.optString("mongolian").equals(c.getString("mongolian"))&&row.optString("transliteration").equals(c.getString("transliteration"))){
    priorTranscriptions.put(c.getString("id"),c.getString("original_transliteration"));
    if(c.has("transliteration_aliases"))row.put("transliteration_aliases",c.getString("transliteration_aliases"));
    else row.remove("transliteration_aliases");
   }
  });

  // Stream bundled overlays entry by entry, including on re-import, without byte-buffer limits.
  streamArray(assets,"cyrillic-additions.json","Trailing spelling data",c->{
   JSONObject row=byId.get(c.getString("id"));
   String spellingKey=c.getString("transliteration");
   if(row!=null&&row.optString("pronunciation_extra").trim().isEmpty()
      &&(spellingKey.equals(row.optString("transliteration"))
         ||spellingKey.equals(priorTranscriptions.get(c.getString("id"))))){
    row.put("pronunciation_extra",c.getString("cyrillic"));
   }
  });

  streamArray(assets,"cyrillic-corrections.json","Trailing cyrillic correction data",c->{
   JSONObject row=byId.get(c.getString("id"));
   String corrKey=c.getString("transliteration");
   if(row!=null&&(corrKey.equals(row.optString("transliteration"))||corrKey.equals(priorTranscriptions.get(c.getString("id"))))&&row.optString("pronunciation_extra").equals(c.getString("from"))){
    row.put("pronunciation_extra",c.getString("to"));
   }
  });

  streamArray(assets,"reference-resolutions.json","Trailing reference data",m->{
   JSONObject row=byId.get(m.getString("id")),target=byId.get(m.getString("target_id"));
   if(row==null||target==null||!row.optString("definition").equals(m.getString("original"))||!target.optString("definition").equals(m.getString("target_definition")))return;
   // An imported change to an intermediate link must also invalidate the overlay.
   JSONArray chain=m.getJSONArray("chain");
   for(int j=0;j<chain.length();j++)if(!byId.containsKey(chain.getString(j))||!byId.get(chain.getString(j)).optString("definition").equals(m.getJSONArray("chain_definitions").getString(j)))return;
   String resolved=m.optString("resolved_definition");
   row.put("resolved_definition",resolved.isEmpty()?target.getString("definition"):resolved);
   String rowTr=row.optString("transliteration"),targetTr=target.optString("transliteration");
   if(row.optString("definition").trim().startsWith("⇒")&&(targetTr.equals(rowTr)||targetTr.equals(priorTranscriptions.get(row.optString("id"))))){
    if(row.optString("pronunciation").trim().isEmpty()&&!target.optString("pronunciation").trim().isEmpty())
     row.put("resolved_pronunciation",target.getString("pronunciation"));
    if(row.optString("audio_file").trim().isEmpty()&&!target.optString("audio_file").trim().isEmpty())
     row.put("resolved_audio_file",target.getString("audio_file"));
   }
  });

  streamArray(assets,"definition-corrections.json","Trailing definition correction data",c->{
   JSONObject row=byId.get(c.getString("id"));
   String defKey=c.getString("transliteration");
   if(row!=null&&(defKey.equals(row.optString("transliteration"))||defKey.equals(priorTranscriptions.get(c.getString("id"))))&&row.optString("definition").equals(c.getString("original"))){
    row.put("resolved_definition",c.getString("definition"));
   }
  });

  EntryAliases.apply(rows);
  OptionalNForms.apply(assets,rows);
 }
}
