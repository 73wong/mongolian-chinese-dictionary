package org.example.mongoldictionary;
import android.content.Context;
import android.os.SystemClock;
import org.json.JSONObject;
import java.util.List;
public final class PerformanceChecks {
 public static String run(Context context)throws Exception {
  DictionaryStore store=new DictionaryStore(context);
  long start=SystemClock.elapsedRealtime();List<JSONObject> first=store.load();long cold=SystemClock.elapsedRealtime()-start;
  start=SystemClock.elapsedRealtime();List<JSONObject> second=new DictionaryStore(context).load();long warm=SystemClock.elapsedRealtime()-start;
  if(first.size()!=second.size()||first.isEmpty()||first.get(0)!=second.get(0))throw new AssertionError("Shared snapshot not reused");
  try{second.clear();throw new AssertionError("Mutable index");}catch(UnsupportedOperationException expected){}if(store.load().size()!=first.size())throw new AssertionError("Caller changed cached list");
  JSONObject reference=null;int expanded=0;
  for(JSONObject row:first){if(row.has("resolved_definition"))expanded++;if(row.optString("id").equals("entry-273dfce2-17d2-5da8-bb58-3fe2f03b42be"))reference=row;}
  if(reference==null||!ReferenceDefinitions.text(reference).contains("弓子")||!reference.optString("definition").startsWith("⇒")||reference.has("audio_file"))throw new AssertionError("Reference overlay/original/audio");
  java.util.List<JSONObject> approved=new java.util.ArrayList<>();
  ReferenceDefinitions.streamArray(context,"definition-corrections.json","Trailing definition correction data",approved::add);
  java.util.Map<String,JSONObject> ids=new java.util.HashMap<>();for(JSONObject row:first)if(ids.put(row.optString("id"),row)!=null)throw new AssertionError("Duplicate ID");
  if(approved.size()<878)throw new AssertionError("Review count: "+approved.size());
  String revolution="entry-0db6ab5b-fa91-53f1-bcd8-4419f9269cdf";
  if(!"qubisqal".equals(ids.get(revolution).getString("transliteration")))throw new AssertionError("Print correction");
  for(String term:new String[]{"χubisχal","qubisqal","χobisχal","qobisqal","qubisqal～qobisqal"}){
   boolean expected=term.equals("χubisχal")||term.equals("qubisqal");
   if(SearchRules.matches(ids.get(revolution),term,2,1,false,false)!=expected
     ||((IndexedDictionary)first).search(term,2,1,false,false,java.util.Collections.emptySet(),false,()->false).stream().anyMatch(r->revolution.equals(r.optString("id")))!=expected)
     throw new AssertionError("Transliteration lookup: "+term);
  }
  String apple="entry-2ed02c3e-eafd-5984-9c14-15c81b94d9fd";
  for(String term:new String[]{"梨","苹果"}){
   if(!SearchRules.matches(ids.get(apple),term,4,1,false)
     ||!((IndexedDictionary)first).search(term,4,1,false,false,java.util.Collections.emptySet(),false,()->false).stream().anyMatch(r->apple.equals(r.optString("id"))))
     throw new AssertionError("Regional sense missing: "+term);
  }
  String lastId="entry-b97b1614-0fc7-5135-ad90-d88414011dc4";
  JSONObject restored=new JSONObject(ids.get(lastId).toString());
  restored.remove("pronunciation_extra");
  ids.put(lastId,restored);
  JSONObject legacy=new JSONObject(ids.get(revolution).toString()).put("transliteration_aliases","qobisqal / qubisqal～qobisqal");
  ids.put(revolution,legacy);
  first=new java.util.ArrayList<>(ids.values());
  // Historical corrections for merged redirects must still match the surviving entry.
  java.util.Map<String,String> redirects=new java.util.HashMap<>();
  for(String[] pair:EntryAliases.PAIRS){
   if(ids.containsKey(pair[0]) || !ids.containsKey(pair[1]) || redirects.put(pair[0],pair[1])!=null)
    throw new AssertionError("Invalid bundled redirect: "+pair[0]+" -> "+pair[1]);
  }
  for(int pass=0;pass<2;pass++){
   for(JSONObject c:approved){
    String id=c.getString("id");
    String target=redirects.getOrDefault(id,id);
    JSONObject row=ids.get(target);
    if(row==null||!ReferenceDefinitions.text(row).equals(c.getString("definition")))
     throw new AssertionError("Review failed: "+id+" -> "+target+" pass="+pass);
   }
   if(pass==0)ReferenceDefinitions.apply(context,first);
  }
  if(legacy.has("transliteration_aliases"))throw new AssertionError("Obsolete search aliases on import");
  if(!"өөх тос".equals(restored.optString("pronunciation_extra")))throw new AssertionError("Spelling overlay on import");
  if(!ids.get("entry-e735e141-9b6e-5a62-af6e-c14e91cee321").optString("transliteration").equals("tentUr tentUr"))throw new AssertionError("Headword correction");
  SearchChecks.run();
  start=SystemClock.elapsedRealtime();int matches=0;for(JSONObject row:first)if(SearchRules.matches(row,"kereg",2,0,false,true))matches++;long search=SystemClock.elapsedRealtime()-start;
  if(matches==0)throw new AssertionError("Missing search results");
  java.io.File dir=new java.io.File(context.getCacheDir(),"perf-"+java.util.UUID.randomUUID());dir.mkdirs();
  Context isolated=new android.content.ContextWrapper(context){@Override public java.io.File getFilesDir(){return dir;}};
  try {
   DictionaryStore local=new DictionaryStore(isolated);DictionaryStore.Plan plan=new DictionaryStore.Plan();
   plan.rows.add(new JSONObject("{\"id\":\"perf\",\"definition\":\"old\"}"));local.commit(plan);
   if(!local.load().get(0).getString("definition").equals("old"))throw new AssertionError("Initial import");
   DictionaryStore.Plan update=new DictionaryStore.Plan();update.rows.add(new JSONObject("{\"id\":\"perf\",\"definition\":\"new\"}"));local.commit(update);
   if(!new DictionaryStore(isolated).load().get(0).getString("definition").equals("new"))throw new AssertionError("Stale import cache");
  }finally {for(java.io.File f:dir.listFiles())f.delete();dir.delete();}
  return "reference overlays="+expanded+"; cache invalidation passed; rows="+first.size()+", initial_load_ms="+cold+", shared_load_ms="+warm+", search_ms="+search+", matches="+matches;
 }
}
