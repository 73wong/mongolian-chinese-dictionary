package org.example.mongoldictionary;
/** Display-only phonetic delimiters; source transcriptions remain unchanged. */
final class PronunciationDisplay {
    static String format(String source) {
        String value=source.trim();if(value.isEmpty())return value;
        StringBuilder result=new StringBuilder();
        for(String part:value.split("[\\n·,]+")){
            String item=part.trim();if(item.isEmpty())continue;
            if((item.startsWith("[")&&item.endsWith("]"))||(item.startsWith("/")&&item.endsWith("/")))item=item.substring(1,item.length()-1).trim();
            if(result.length()>0)result.append(", ");result.append("[").append(item).append("]");
        }
        return result.toString();
    }
}
