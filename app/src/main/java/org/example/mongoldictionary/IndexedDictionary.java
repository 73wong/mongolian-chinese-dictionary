package org.example.mongoldictionary;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.LruCache;
import java.io.*;
import java.util.*;
import org.json.JSONObject;

/** Disk-backed rows: no full JSON graph is needed to open or search the dictionary. */
final class IndexedDictionary extends AbstractList<JSONObject> {
    static final class SearchPage {
        final List<JSONObject> items;
        final boolean hasMore;
        SearchPage(List<JSONObject> items, boolean hasMore) {
            this.items = items;
            this.hasMore = hasMore;
        }
    }

    private final SQLiteDatabase db;
    private final int count;
    private final LruCache<Integer,JSONObject> cache=new LruCache<>(512);
    private static IndexedDictionary shared;
    private static String sharedVersion;
    static synchronized IndexedDictionary open(Context context)throws Exception {
        String version;
        try(InputStream in=context.getAssets().open("dictionary-db-version.txt")){version=new String(DictionaryStore.read(in,1024),java.nio.charset.StandardCharsets.UTF_8).trim();}
        String identity=context.getFilesDir().getAbsolutePath()+":"+version;
        if(shared!=null&&identity.equals(sharedVersion))return shared;
        File directory=new File(context.getFilesDir(),"indexed-dictionary");directory.mkdirs();
        File target=new File(directory,version+".db");
        if(!target.isFile()){
            File temporary=new File(directory,version+".tmp");
            java.security.MessageDigest digest=java.security.MessageDigest.getInstance("SHA-256");
            try(InputStream in=context.getAssets().open("dictionary.db");FileOutputStream out=new FileOutputStream(temporary)){
                byte[] buffer=new byte[65536];int length;while((length=in.read(buffer))!=-1){out.write(buffer,0,length);digest.update(buffer,0,length);}out.getFD().sync();
            }
            if(!DictionaryStore.hex(digest.digest()).equals(version)){temporary.delete();throw new IOException("Dictionary database checksum mismatch");}
            if(BuildConfig.LITE){
                try(SQLiteDatabase staged=SQLiteDatabase.openDatabase(temporary.getPath(),null,SQLiteDatabase.OPEN_READWRITE)){
                    staged.disableWriteAheadLogging();
                    staged.beginTransaction();
                    try {createSearchIndexes(staged);staged.setTransactionSuccessful();}
                    finally {staged.endTransaction();}
                }
            }
            if(!temporary.renameTo(target))throw new IOException("Cannot install dictionary database");
        }
        shared=new IndexedDictionary(SQLiteDatabase.openDatabase(target.getPath(),null,SQLiteDatabase.OPEN_READONLY));sharedVersion=identity;return shared;
    }
    private static void createSearchIndexes(SQLiteDatabase output) {
        for(String column:new String[]{"n","c","f","fc"})output.execSQL("CREATE INDEX search_"+column+" ON search_values("+column+",field,pos)"+(column.startsWith("f")?" WHERE field IN (2, 5)":""));
    }

    interface Loader { List<JSONObject> load() throws Exception; }
    private static String importedKey;
    private static IndexedDictionary imported;
    static synchronized IndexedDictionary imported(Context context,File source,Loader loader)throws Exception {
        String version;
        try(InputStream in=context.getAssets().open("dictionary-db-version.txt")){version=new String(DictionaryStore.read(in,1024),java.nio.charset.StandardCharsets.UTF_8).trim();}
        // Rebuild imported indexes after correcting spelling overlay matching and example transliteration search.
        String key="overlay-v6:"+source.getAbsolutePath()+":"+source.lastModified()+":"+source.length()+":"+version;
        if(key.equals(importedKey)&&imported!=null)return imported;
        String digest=DictionaryStore.hex(java.security.MessageDigest.getInstance("SHA-256").digest(key.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        File directory=new File(context.getFilesDir(),"indexed-dictionary");directory.mkdirs();
        File target=new File(directory,"import-"+digest+".db");
        if(!target.isFile()){
            List<JSONObject> rows=loader.load();
            File temporary=new File(directory,"import-"+digest+".tmp");temporary.delete();
            SQLiteDatabase output=SQLiteDatabase.openOrCreateDatabase(temporary,null);
            try {
                output.execSQL("CREATE TABLE entries(pos INTEGER PRIMARY KEY,id TEXT UNIQUE NOT NULL,payload TEXT NOT NULL)");
                output.execSQL("CREATE TABLE search_values(pos INTEGER,field INTEGER,n TEXT,c TEXT,f TEXT,fc TEXT)");
                output.beginTransaction();
                try(android.database.sqlite.SQLiteStatement entry=output.compileStatement("INSERT INTO entries VALUES(?,?,?)");android.database.sqlite.SQLiteStatement value=output.compileStatement("INSERT INTO search_values VALUES(?,?,?,?,?,?)")){
                    for(int pos=0;pos<rows.size();pos++){
                        JSONObject row=rows.get(pos);entry.bindLong(1,pos);entry.bindString(2,row.getString("id"));entry.bindString(3,row.toString());entry.executeInsert();
                        for(int field=0;field<SearchRules.FIELDS.length;field++){
                            for(String variant:SearchRules.fieldVariants(row,field,false)){
                                String folded=variant.toLowerCase(java.util.Locale.ROOT);value.clearBindings();value.bindLong(1,pos);value.bindLong(2,field+1);value.bindString(3,variant);value.bindString(4,folded);
                                if(field==1){value.bindString(5,fuzzy(variant));value.bindString(6,fuzzy(folded));}value.executeInsert();
                            }
                        }
                        for(String variant:SearchRules.exampleTranslitVariants(row,false)){
                            String folded=variant.toLowerCase(java.util.Locale.ROOT);value.clearBindings();value.bindLong(1,pos);value.bindLong(2,5);value.bindString(3,variant);value.bindString(4,folded);value.bindString(5,fuzzy(variant));value.bindString(6,fuzzy(folded));value.executeInsert();
                        }
                    }
                    createSearchIndexes(output);
                    output.setTransactionSuccessful();
                }finally{output.endTransaction();}
            }finally{output.close();}
            if(!temporary.renameTo(target))throw new IOException("Cannot install imported index");
        }
        imported=new IndexedDictionary(SQLiteDatabase.openDatabase(target.getPath(),null,SQLiteDatabase.OPEN_READONLY));importedKey=key;return imported;
    }
    static synchronized void invalidateImported(){importedKey=null;}
    private IndexedDictionary(SQLiteDatabase database){db=database;try(Cursor c=db.rawQuery("SELECT count(*) FROM entries",null)){c.moveToFirst();count=c.getInt(0);}}
    @Override public int size(){return count;}
    @Override public JSONObject get(int position){
        if(position<0||position>=count)throw new IndexOutOfBoundsException();
        JSONObject row=cache.get(position);if(row!=null)return row;
        try(Cursor c=db.rawQuery("SELECT payload FROM entries WHERE pos=?",new String[]{String.valueOf(position)})){
            if(!c.moveToFirst())throw new IllegalStateException("Missing dictionary row");row=new JSONObject(c.getString(0));cache.put(position,row);return row;
        }catch(org.json.JSONException e){throw new IllegalStateException(e);}
    }

    int countAudio(){
        try(Cursor c=db.rawQuery("SELECT count(*) FROM entries WHERE payload LIKE '%\"audio_file\":\"_%' AND payload NOT LIKE '%\"audio_file\":\"\"%'",null)){
            return c.moveToFirst()?c.getInt(0):0;
        }
    }

    private static String fuzzy(String value){return value.replace('u','o').replace('U','O').replace('d','t').replace('g','k');}

    /** Fast ranked search using single-query JOINs and bounded page size (eliminates N+1 queries). */
    SearchPage searchPage(String query,int scope,int mode,boolean folded,boolean ambiguous,Set<String> favorites,boolean starsOnly,int limit,java.util.function.BooleanSupplier cancelled){
        return searchPage(query,scope,mode,folded,ambiguous,false,favorites,starsOnly,limit,cancelled);
    }

    SearchPage searchPage(String query,int scope,int mode,boolean folded,boolean ambiguous,boolean foldCyrillic,Set<String> favorites,boolean starsOnly,int limit,java.util.function.BooleanSupplier cancelled){
        String q=SearchRules.prepare(query,folded);
        if(q.isEmpty())return new SearchPage(Collections.emptyList(),false);

        // Fast path when filtering inside favorites: look up only favorited entries directly by ID.
        if(starsOnly){
            List<JSONObject> favHits=new ArrayList<>();
            Map<String,JSONObject> lookup=byId();
            for(String id:favorites){
                if(cancelled.getAsBoolean())return new SearchPage(Collections.emptyList(),false);
                JSONObject row=lookup.get(id);
                if(row!=null&&SearchRules.matches(row,query,scope,mode,folded,ambiguous,foldCyrillic))favHits.add(row);
            }
            return new SearchPage(favHits,false);
        }

        String cyrQuery=foldCyrillic&&!folded?SearchRules.prepare(query,true):q;
        String tq=SearchRules.prepare(TransliterationDisplay.toSearchAscii(query),folded);
        String litColumn=folded?"c":"n";
        String transColumn=ambiguous?(folded?"fc":"f"):litColumn;
        String transQuery=ambiguous?fuzzy(tq):tq;

        LinkedHashMap<Integer,JSONObject> collected=new LinkedHashMap<>();
        boolean hasMore=false;

        // For Contains (3) or Prefix (0), prioritize exact matches first, then prefix, then contains.
        int[] stages=(mode==3)?new int[]{1,0,3}:(mode==0)?new int[]{1,0}:new int[]{mode};
        for(int stage:stages){
            if(cancelled.getAsBoolean())return new SearchPage(Collections.emptyList(),false);
            int remaining=limit-collected.size();
            if(remaining<=0){hasMore=true;break;}
            if(collectStage(query,scope,mode,folded,ambiguous,foldCyrillic,q,cyrQuery,transQuery,litColumn,transColumn,stage,remaining+1,false,collected,cancelled)){
                hasMore=true;
            }
            if(collected.size()>limit){
                hasMore=true;
                break;
            }
            if(stage==3&&(scope==0||(scope==2&&mode==3)||(scope==1&&mode==3&&SearchRules.hasMongolScript(q)))){
                remaining=limit-collected.size();
                if(remaining<=0){hasMore=true;break;}
                if(collectStage(query,scope,mode,folded,ambiguous,foldCyrillic,q,cyrQuery,transQuery,litColumn,transColumn,stage,remaining+1,true,collected,cancelled)){
                    hasMore=true;
                }
                if(collected.size()>limit){
                    hasMore=true;
                    break;
                }
            }
        }

        List<JSONObject> items=new ArrayList<>(Math.min(limit,collected.size()));
        for(JSONObject row:collected.values()){
            if(items.size()>=limit){hasMore=true;break;}
            items.add(row);
        }
        return new SearchPage(items,hasMore);
    }

    private boolean collectStage(String rawQuery,int scope,int requestedMode,boolean folded,boolean ambiguous,boolean foldCyrillic,String q,String cyrQuery,String transQuery,String litColumn,String transColumn,int sqlMode,int fetchLimit,boolean examplePass,LinkedHashMap<Integer,JSONObject> collected,java.util.function.BooleanSupplier cancelled){
        List<String> args=new ArrayList<>();
        String where;
        if(examplePass){
            if(scope==1){
                where="sv.field=4 AND ("+predicate("sv."+litColumn,sqlMode)+")";
                addArgs(args,q,sqlMode);
            }else{
                where="sv.field=5 AND ("+predicate("sv."+transColumn,sqlMode)+")";
                addArgs(args,transQuery,sqlMode);
            }
        }else if(scope==2){
            where="sv.field=? AND ("+predicate("sv."+transColumn,sqlMode)+")";
            args.add("2");addArgs(args,transQuery,sqlMode);
        }else if(scope==3){
            String cyrCol=(folded||foldCyrillic)?"c":"n";
            where="sv.field=? AND ("+predicate("sv."+cyrCol,sqlMode)+")";
            args.add("3");addArgs(args,cyrQuery,sqlMode);
        }else if(scope!=0){
            where="sv.field=? AND ("+predicate("sv."+litColumn,sqlMode)+")";
            args.add(String.valueOf(scope));addArgs(args,q,sqlMode);
        }else if(foldCyrillic&&!folded){
            if(!ambiguous&&transQuery.equals(q)){
                where="((sv.field=3 AND "+predicate("sv.c",sqlMode)+") OR (sv.field IN (1,2,4) AND "+predicate("sv.n",sqlMode)+"))";
                addArgs(args,cyrQuery,sqlMode);addArgs(args,q,sqlMode);
            }else{
                where="((sv.field=2 AND "+predicate("sv."+transColumn,sqlMode)+") OR (sv.field=3 AND "+predicate("sv.c",sqlMode)+") OR (sv.field IN (1,4) AND "+predicate("sv.n",sqlMode)+"))";
                addArgs(args,transQuery,sqlMode);addArgs(args,cyrQuery,sqlMode);addArgs(args,q,sqlMode);
            }
        }else if(!ambiguous&&transQuery.equals(q)){
            where="(sv.field IN (1,2,3,4) AND "+predicate("sv."+litColumn,sqlMode)+")";
            addArgs(args,q,sqlMode);
        }else{
            where="((sv.field=2 AND "+predicate("sv."+transColumn,sqlMode)+") OR (sv.field IN (1,3,4) AND "+predicate("sv."+litColumn,sqlMode)+"))";
            addArgs(args,transQuery,sqlMode);addArgs(args,q,sqlMode);
        }
        // Over-fetch slightly when deduplicating across earlier stages to keep pagination accurate.
        int targetSize=collected.size()+fetchLimit;
        int sqlLimit=targetSize+1;
        args.add(String.valueOf(sqlLimit));
        // Avoid global temp B-tree sort before LIMIT so single-char & prefix queries return in milliseconds.
        String sql="SELECT DISTINCT e.pos, e.payload FROM search_values sv JOIN entries e ON e.pos=sv.pos WHERE "+where+" LIMIT ?";
        int seenInStage=0;
        try(Cursor cursor=db.rawQuery(sql,args.toArray(new String[0]))){
            while(cursor.moveToNext()){
                if(cancelled.getAsBoolean())return false;
                seenInStage++;
                int pos=cursor.getInt(0);
                if(collected.containsKey(pos))continue;
                JSONObject row=cache.get(pos);
                if(row==null){
                    try{row=new JSONObject(cursor.getString(1));cache.put(pos,row);}
                    catch(org.json.JSONException ignored){continue;}
                }
                if(SearchRules.matches(row,rawQuery,scope,requestedMode,folded,ambiguous,foldCyrillic)){
                    collected.put(pos,row);
                    if(collected.size()>=targetSize)break;
                }
            }
        }
        return seenInStage>=sqlLimit;
    }

    List<JSONObject> search(String query,int scope,int mode,boolean folded,boolean ambiguous,Set<String> favorites,boolean starsOnly,java.util.function.BooleanSupplier cancelled){
        return searchPage(query,scope,mode,folded,ambiguous,favorites,starsOnly,500,cancelled).items;
    }

    private static String predicate(String column,int mode){
        if(mode==1)return column+"=?";
        if(mode==0)return column+">=? AND "+column+"<?";
        if(mode==2)return "substr("+column+",-length(?))=?";
        return "instr("+column+",?)>0";
    }
    private static void addArgs(List<String> args,String query,int mode){args.add(query);if(mode==0)args.add(query+"\uDBFF\uDFFF");else if(mode==2)args.add(query);}
    private Map<String,JSONObject> idView;
    private final LruCache<String,Integer> idPositions=new LruCache<>(512);
    private Set<String> orderedKeys;
    int positionFor(Object key){
        if(!(key instanceof String))return -1;
        Integer cached=idPositions.get((String)key);if(cached!=null)return cached;
        int position=-1;
        try(Cursor c=db.rawQuery("SELECT pos FROM entries WHERE id=?",new String[]{(String)key})){if(c.moveToFirst())position=c.getInt(0);}
        idPositions.put((String)key,position);return position;
    }
    private synchronized Set<String> orderedKeys(){
        if(orderedKeys==null){
            String[] ids=new String[count];
            try(Cursor c=db.rawQuery("SELECT id,pos FROM entries ORDER BY id",null)){while(c.moveToNext())ids[c.getInt(1)]=c.getString(0);}
            orderedKeys=Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(ids)));
        }
        return orderedKeys;
    }
    synchronized Map<String,JSONObject> byId(){
        if(idView!=null)return idView;
        // Dashboard access is proportional to enrolled cards, never the full dictionary.
        Set<String> keys=new AbstractSet<String>(){
            @Override public int size(){return count;}
            @Override public boolean contains(Object key){return positionFor(key)>=0;}
            @Override public Iterator<String> iterator(){return orderedKeys().iterator();}
        };
        Set<String> readOnlyKeys=Collections.unmodifiableSet(keys);
        idView=new AbstractMap<String,JSONObject>(){
            @Override public int size(){return count;}
            @Override public boolean containsKey(Object key){return positionFor(key)>=0;}
            @Override public Set<String> keySet(){return readOnlyKeys;}
            @Override public JSONObject get(Object key){int position=positionFor(key);return position<0?null:IndexedDictionary.this.get(position);}
            @Override public Set<Map.Entry<String,JSONObject>> entrySet(){return new AbstractSet<Map.Entry<String,JSONObject>>(){
                public int size(){return count;}
                public Iterator<Map.Entry<String,JSONObject>> iterator(){Iterator<String> iterator=readOnlyKeys.iterator();return new Iterator<Map.Entry<String,JSONObject>>(){public boolean hasNext(){return iterator.hasNext();}public Map.Entry<String,JSONObject> next(){String key=iterator.next();return new SimpleImmutableEntry<>(key,get(key));}};}
            };}
        };
        return idView;
    }
}
