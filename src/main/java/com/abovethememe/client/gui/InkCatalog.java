package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.InkSentence;

import java.util.*;

/** Keep every registry key, including homonyms and entries without a translation. */
final class InkCatalog {
    private record Entry(String name,String lower,String id,String namespace) {}
    private final List<Entry> rows=new ArrayList<>();
    private final Map<String,String> byName=new HashMap<>();

    void add(String label,String id) {
        if (id==null || id.isBlank()) return;
        String name=label==null || label.isBlank()?id:label.strip();
        String lower=name.toLowerCase(Locale.ROOT);
        byName.merge(lower,id,(a,b)->a.equals(b)?a:"");
        int colon=id.indexOf(':');
        rows.add(new Entry(name,lower,id,colon<0?"":id.substring(0,colon)));
    }
    boolean contains(String value) {
        return byName.containsKey(value.toLowerCase(Locale.ROOT));
    }
    String resolve(String name) {
        String id=byName.get(name.toLowerCase(Locale.ROOT));
        if (id==null) return name;
        if (id.isEmpty()) throw InkSentence.error("有多个「"+name+"」，用寻词选中对应模组");
        return id;
    }
    void suggest(String field,String query,Set<String> exact,Set<String> rest) {
        boolean filtered=query.startsWith("@");
        String[] parts=filtered?query.substring(1).strip().split("\\s+",2):new String[]{""};
        String term=filtered?(parts.length==2?parts[1]:""):query;
        for (var row:rows) {
            if (filtered && !row.namespace().startsWith(parts[0])) continue;
            boolean match=row.id().equals(term) || row.lower().equals(term)
                    || row.id().substring(row.namespace().length()+1).equals(term);
            if (!match && !row.lower().contains(term) && !row.id().contains(term)) continue;
            // A localized, unique vanilla name keeps existing shortcuts readable. A modded selection
            // always carries the exact key, even if it happens to have the same label as vanilla.
            boolean shortName=row.namespace().equals("minecraft") && row.id().equals(byName.get(row.lower()))
                    && !row.name().matches(".*[;；，=＝+、].*");
            (match?exact:rest).add(field+"="+(shortName?row.name():row.id()));
        }
    }
}
