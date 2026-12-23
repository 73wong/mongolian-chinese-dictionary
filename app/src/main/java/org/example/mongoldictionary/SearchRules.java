package org.example.mongoldictionary;
import org.json.JSONObject;
import java.text.Normalizer;
import java.util.Locale;
/** Optional transliteration equivalences; FVS/joiners fold for search while NNBSP/MVS stay distinct. */
public final class SearchRules {
    public static final String[] FIELDS={"mongolian","transliteration","pronunciation_extra","definition"};
    private static boolean isMongolSearchControl(char c){
        return (c>='\u180b'&&c<='\u180d')||c=='\u180f'||c=='\u200c'||c=='\u200d';
    }
    public static String prepare(String s,boolean ignoreCase){
        StringBuilder b=new StringBuilder(s.length());
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);
            if(isMongolSearchControl(c))continue;
            b.append((c>='\u2010'&&c<='\u2015')||c=='\u2212'||c=='\uFF0D'?'-':c);
        }
        String n=Normalizer.normalize(b.toString().trim(),Normalizer.Form.NFC);
        return ignoreCase?n.toLowerCase(Locale.ROOT):n;
    }
    // Only a spaced slash denotes alternatives; slash-number homonym labels stay literal.
    public static String[] variants(String value,int field){
        if(field==2)return value.split("\\n");
        if(field==1){
            java.util.LinkedHashSet<String> forms=new java.util.LinkedHashSet<>();
            for(String form:value.split(" / ")){
                String[] expanded=(form.startsWith("-")&&form.length()>1)?new String[]{form,form.substring(1)}:new String[]{form};
                for(String item:expanded){
                    forms.add(item);
                    if(item.endsWith("(n)")&&item.length()>3){
                        String stem=item.substring(0,item.length()-3);forms.add(stem);forms.add(stem+"n");
                    }
                }
            }
            return forms.toArray(new String[0]);
        }
        return new String[]{value};
    }
    // Keep in sync with search_variants in tools/build_dictionary_db.py.
    static String[] fieldVariants(JSONObject row,int field,boolean ignoreCase){
        String original=prepare(row.optString(FIELDS[field]),ignoreCase);
        // Explicit, search-only forms from the print review. Keep the headword unchanged.
        if(field==1 && row.has("transliteration_aliases")){
            String aliases=prepare(row.optString("transliteration_aliases"),ignoreCase);
            if(!aliases.isEmpty())return variants(original+" / "+aliases,field);
        }
        if(field==0){
            OptionalNForms forms=OptionalNForms.get(row);
            if(forms!=null){
                String plain=prepare(forms.plain,ignoreCase),nasal=prepare(forms.nasal,ignoreCase);
                return original.equals(plain)
                        ?new String[]{original,nasal}
                        :new String[]{original,plain,nasal};
            }
        }
        if(field!=3)return variants(original,field);
        String display=row.optString("resolved_definition");
        if(display.isEmpty())return variants(original,field);
        String preparedDisplay=prepare(display,ignoreCase);
        boolean isRedirect=original.indexOf('⇒')>=0||original.indexOf('→')>=0||original.indexOf('＝')>=0;
        if(!display.contains("〈蒙古国〉")&&(isRedirect||preparedDisplay.equals(original)))return variants(original,field);
        display=preparedDisplay;
        java.util.LinkedHashSet<String> forms=new java.util.LinkedHashSet<>();
        forms.add(original);
        forms.add(display);
        for(String sense:display.split("[①-⑳]|〔[^〕]+〕")){
            String gloss=sense.replaceAll("〈[^〉]+〉|\\([^)]*\\)","").split("[：。；（]",2)[0];
            for(String term:gloss.split("，"))if(!term.trim().isEmpty())forms.add(term.trim());
        }
        return forms.toArray(new String[0]);
    }
    public static boolean matches(JSONObject row,String query,int scope,int mode,boolean ignoreCase){
        return matches(row,query,scope,mode,ignoreCase,false);
    }
    public static boolean matches(JSONObject row,String query,int scope,int mode,boolean ignoreCase,boolean fuzzy){
        return matches(row,query,scope,mode,ignoreCase,fuzzy,false);
    }
    public static boolean matches(JSONObject row,String query,int scope,int mode,boolean ignoreCase,boolean fuzzy,boolean foldCyrillic){
        String rawTrimmed=prepare(query,false);if(rawTrimmed.isEmpty())return false;
        String q=ignoreCase?prepare(query,true):rawTrimmed;
        String cyrQ=foldCyrillic&&!ignoreCase?prepare(query,true):q;
        String tq=prepare(TransliterationDisplay.toSearchAscii(query),ignoreCase);
        for(int i=0;i<FIELDS.length;i++){
            if(scope!=0&&scope!=i+1)continue;
            boolean fieldFold=ignoreCase||(foldCyrillic&&i==2);
            String target=i==1?tq:(i==2?cyrQ:q);
            // Multiple Cyrillic variants are independent alternatives, not a joined word.
            String[] variants=fieldVariants(row,i,fieldFold);
            for(String v:variants)if(fuzzy&&i==1?transliterationMatches(v,target,mode):(mode==0?v.startsWith(target):mode==1?v.equals(target):mode==2?v.endsWith(target):v.contains(target)))return true;
        }return false;
    }
    private static char equivalent(char c){
        if(c=='u')return 'o';if(c=='U')return 'O';
        if(c=='d')return 't';if(c=='g')return 'k';
        return c;
    }
    private static boolean transliterationMatches(String value,String query,int mode){
        int last=value.length()-query.length();if(last<0)return false;
        if(mode==1&&last!=0)return false;
        int first=mode==2?last:0,end=mode==0||mode==1?0:last;
        for(int offset=first;offset<=end;offset++){
            boolean matched=true;
            for(int i=0;i<query.length();i++){
                if(equivalent(value.charAt(offset+i))!=equivalent(query.charAt(i))){matched=false;break;}
            }
            if(matched)return true;
        }return false;
    }
}
