package com.abovethememe.fabric;

import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

public final class RecipeMatcher {
    private RecipeMatcher() {}
    /** Return the ingredient for each input. An augmenting path lets a more specific
     * ingredient displace an earlier wildcard, even for recipes containing duplicates. */
    public static <T> int[] findMatches(List<T> inputs,List<? extends Predicate<T>> ingredients) {
        int n=inputs.size();
        if (ingredients.size()!=n) return null;
        int[] source=new int[n],result=new int[n];
        Arrays.fill(source,-1);
        for (int i=0;i<n;i++) if (!assign(inputs,ingredients,source,new boolean[n],i)) return null;
        for (int j=0;j<n;j++) result[source[j]]=j;
        return result;
    }
    private static <T> boolean assign(List<T> inputs,List<? extends Predicate<T>> predicates,
                                      int[] source,boolean[] visited,int input) {
        for (int i=0;i<source.length;i++) {
            if (visited[i] || !predicates.get(i).test(inputs.get(input))) continue;
            visited[i]=true;
            if (source[i]<0 || assign(inputs,predicates,source,visited,source[i])) {
                source[i]=input;
                return true;
            }
        }
        return false;
    }
}
