package org.example.mongoldictionary;
import android.content.*;
import java.io.*;
import java.util.*;
import org.json.*;
public final class OfflineChecks {
 public static String run(Context context)throws Exception {
  File dir=new File(context.getCacheDir(),"offline-validation");ImportChecks.delete(dir);dir.mkdirs();
  Context isolated=new ContextWrapper(context){@Override public File getFilesDir(){return dir;} @Override public File getCacheDir(){return dir;}};
  try {
   DictionaryStore store=new DictionaryStore(isolated);List<JSONObject> rows=store.load();
   ImportChecks.require(rows.size()==ImportChecks.bundledCount(isolated),"bundled dictionary count");
   int mand=0,mend=0,audio=0;JSONObject sample=null;
   for(JSONObject row:rows){
    if(SearchRules.matches(row,"mand",2,0,false,false))mand++;
    if(SearchRules.matches(row,"mend",2,0,false,false))mend++;
    if(!row.optString("audio_file").isEmpty()){ImportChecks.require(store.hasAudio(row),"missing bundled recording");audio++;if("kereg".equals(row.optString("transliteration")))sample=row;}
   }
   ImportChecks.require(audio==25910&&mand==14&&mend==11,"prefix search missing entries");
   ImportChecks.require(!new File(dir,"audio").exists(),"audio inventory must not copy files");
   ImportChecks.require(sample != null && !store.voice.installed(), "Expected standalone full install");
   // Even an old cached MP3 must not shadow the new bundled Opus.
   File stale = new File(dir, "audio/" + sample.getString("audio_file"));
   ImportChecks.require(stale.getParentFile().mkdirs() && stale.createNewFile(), "Cache fixture");
   VoicePackChecks.play(store.audio(sample), ".ogg");
   JSONObject original = new JSONObject().put("audio_file",
           "141499665acd22b77ba4b5261d90d602632c49fa49701915c1bec2602787f130.mp3");
   VoicePackChecks.play(store.audio(original), ".mp3");
   ByteArrayOutputStream backup = new ByteArrayOutputStream();
   store.export(backup, Collections.singletonList(sample));
   DictionaryStore.Plan fresh = store.preview(new ByteArrayInputStream(backup.toByteArray()), Collections.emptyList());
   ImportChecks.require(fresh.audioAdded == 1 && fresh.audio.keySet().iterator().next().endsWith(".ogg"),
           "Missing exported Opus");
   DictionaryStore.Plan again = store.preview(new ByteArrayInputStream(backup.toByteArray()), Collections.singletonList(sample));
   ImportChecks.require(again.unchanged == 1 && again.audioAdded == 0, "Changed source ID on round trip");
   String path = "audio/" + sample.getString("audio_file").replace(".mp3", ".ogg");
   byte[] different = ImportChecks.zip("id,audio_file\n"+sample.getString("id")+","+path+"\n", path, new byte[]{1,2,3});
   DictionaryStore.Plan edit = store.preview(new ByteArrayInputStream(different), Collections.singletonList(sample));
   ImportChecks.require(edit.updated == 1 && edit.audioAdded == 1, "Did not detect changed audio");
   return rows.size()+" entries, "+audio+" audio references, standalone Opus/MP3 playback and export passed";
  }finally{ImportChecks.delete(dir);}
 }
}
