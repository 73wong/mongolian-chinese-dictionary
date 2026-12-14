package org.example.mongoldictionary;
import org.json.*;
import java.util.*;
final class EntryAliasesChecks {
 static void run()throws Exception{
  checkMori();
  checkNasu();
  JSONObject old=new JSONObject().put("id",EntryAliases.OLD),keep=new JSONObject().put("id",EntryAliases.KEEP).put("mongolian","ᠭᠣᠷᠢᠶ᠎ᠠ(᠊ᠨ)").put("audio_file","original.mp3");
  List<JSONObject> rows=new ArrayList<>(Arrays.asList(old,keep));EntryAliases.apply(rows);EntryAliases.apply(rows);
  if(rows.size()!=1||rows.get(0)!=keep)throw new AssertionError("Wrong duplicate retained");
  JSONObject data=new JSONObject().put("cards",new JSONObject().put(EntryAliases.OLD,new JSONObject().put("last",200).put("seen",3).put("lapses",1)).put(EntryAliases.KEEP,new JSONObject().put("last",100).put("seen",2).put("lapses",0)))
   .put("history",new JSONArray().put(new JSONObject().put("id",EntryAliases.OLD)))
   .put("round",new JSONObject().put("ids",new JSONArray().put(EntryAliases.OLD).put(EntryAliases.KEEP).put("other")).put("index",2).put("results",new JSONArray().put(new JSONObject().put("id",EntryAliases.OLD)).put(new JSONObject().put("id",EntryAliases.KEEP))));
  if(!EntryAliases.migrate(data)||EntryAliases.migrate(data))throw new AssertionError("Migration not idempotent");
  JSONObject card=data.getJSONObject("cards").getJSONObject(EntryAliases.KEEP);
  if(card.getLong("last")!=200||card.getInt("seen")!=5||data.getJSONObject("cards").has(EntryAliases.OLD))throw new AssertionError("Progress lost");
  if(!EntryAliases.KEEP.equals(data.getJSONArray("history").getJSONObject(0).getString("id"))||data.getJSONObject("round").getJSONArray("ids").length()!=2||data.getJSONObject("round").getInt("index")!=1||data.getJSONObject("round").getJSONArray("results").length()!=1)throw new AssertionError("History or round migration failed");
 }
 static void checkMori()throws Exception{
  JSONObject keep=new JSONObject().put("id",EntryAliases.MORI_KEEP).put("mongolian","ᠮᠣᠷᠢ(᠊ᠨ)").put("audio_file","mori.mp3");
  List<JSONObject> rows=new ArrayList<>(Arrays.asList(new JSONObject().put("id",EntryAliases.MORI_OLD),keep));
  EntryAliases.apply(rows);if(rows.size()!=1||rows.get(0)!=keep)throw new AssertionError("Mori canonical entry lost");
  Set<String> favorites=new HashSet<>(Arrays.asList(EntryAliases.MORI_OLD));EntryAliases.migrateFavorites(favorites);
  if(!favorites.contains(EntryAliases.MORI_KEEP)||favorites.size()!=1)throw new AssertionError("Mori favorite lost");
  JSONObject data=new JSONObject().put("cards",new JSONObject().put(EntryAliases.MORI_OLD,new JSONObject().put("seen",3).put("last",100)));
  if(!EntryAliases.migrate(data)||EntryAliases.migrate(data)||data.getJSONObject("cards").getJSONObject(EntryAliases.MORI_KEEP).getInt("seen")!=3)throw new AssertionError("Mori study migration failed");
 }

 static void checkNasu()throws Exception{
  JSONObject keep=new JSONObject().put("id",EntryAliases.NASU_KEEP).put("pronunciation_extra","нас(ан)").put("audio_file","nasu.mp3");
  List<JSONObject> rows=new ArrayList<>(Arrays.asList(new JSONObject().put("id",EntryAliases.NASU_OLD),keep));
  EntryAliases.apply(rows);if(rows.size()!=1||rows.get(0)!=keep)throw new AssertionError("Nasu complete entry lost");
  Set<String> favorites=new HashSet<>(Arrays.asList(EntryAliases.NASU_OLD));EntryAliases.migrateFavorites(favorites);
  if(!favorites.contains(EntryAliases.NASU_KEEP)||favorites.size()!=1)throw new AssertionError("Nasu favorite lost");
  JSONObject data=new JSONObject().put("cards",new JSONObject().put(EntryAliases.NASU_OLD,new JSONObject().put("seen",3).put("last",100)));
  if(!EntryAliases.migrate(data)||EntryAliases.migrate(data)||data.getJSONObject("cards").getJSONObject(EntryAliases.NASU_KEEP).getInt("seen")!=3)throw new AssertionError("Nasu study migration failed");
 }
}
