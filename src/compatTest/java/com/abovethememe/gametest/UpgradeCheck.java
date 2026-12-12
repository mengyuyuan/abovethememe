package com.abovethememe.gametest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeMap;

/** Only completed, matching native/host actions are recorded. */
final class UpgradeCheck {
    private UpgradeCheck() {}
    private static final TreeMap<String,String> results=new TreeMap<>();
    static synchronized void passed(String id,String testName,String nativeObservation,String graftedObservation) {
        var cells=List.of(id,testName,nativeObservation,graftedObservation);
        if (!nativeObservation.equals(graftedObservation)
                || cells.stream().anyMatch(s->s.isBlank() || s.matches("(?s).*[\\t\\r\\n].*")))
            throw new AssertionError(cells.toString());
        String row=String.join("\t",cells);
        String prev=results.putIfAbsent(id+"\t"+testName,row);
        if (prev!=null && !prev.equals(row)) throw new AssertionError("Inconsistent observations for "+id);
        try {
            Files.writeString(Path.of("knife-upgrade-actions.tsv"),"item\ttest\tnative_result\tgrafted_result\n"
                    + String.join("\n",results.values())+"\n");
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }
}
