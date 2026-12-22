package org.example.mongoldictionary;

import org.json.*;
import java.util.*;

/** User-confirmed duplicates: keep the optional-n headwords. */
final class EntryAliases {
 static final String OLD="entry-1b99bb94-7b3d-526b-81b2-9657f0014505";
 static final String KEEP="entry-7a0b1cc0-12ee-5b61-a9c7-da654c9c8eee";
 static final String MORI_OLD="entry-34f37f2a-a4d8-5577-bdf5-79dd1684271c";
 static final String MORI_KEEP="entry-f655db43-3670-55ae-b3f6-3307a1a9dee7";
 static final String NASU_OLD="entry-e39f1ec0-3c3a-5489-a60b-daf9597936eb";
 static final String NASU_KEEP="entry-822c4bce-32e8-50c8-93b5-800c3d0bb1db";
 static final String[][] PAIRS=allPairs();
 static String[][] allPairs(){List<String[]> all=new ArrayList<>();Collections.addAll(all,new String[]{OLD,KEEP},new String[]{MORI_OLD,MORI_KEEP},new String[]{NASU_OLD,NASU_KEEP});Collections.addAll(all,OptionalNAliases.PAIRS);return all.toArray(new String[0][]);}
 static void migrateFavorites(Set<String> favorites){for(String[] pair:PAIRS)if(favorites.remove(pair[0]))favorites.add(pair[1]);}
 static void apply(List<JSONObject> rows){
  Set<String> present=new HashSet<>(),removed=new HashSet<>();
  for(JSONObject row:rows)present.add(row.optString("id"));
  for(String[] pair:PAIRS)if(present.contains(pair[1]))removed.add(pair[0]);
  rows.removeIf(row->removed.contains(row.optString("id")));
 }
}
