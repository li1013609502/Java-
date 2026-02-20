package com.codex.devenv.util;

import java.util.Comparator;

public final class VersionComparator implements Comparator<String> {
    public static final Comparator<String> DESC = new Comparator<String>() {
        private final VersionComparator asc = new VersionComparator();

        @Override
        public int compare(String a, String b) {
            return asc.compare(b, a);
        }
    };

    @Override
    public int compare(String a, String b) {
        String[] pa = a.split("[^0-9]+");
        String[] pb = b.split("[^0-9]+");
        int max = Math.max(pa.length, pb.length);
        for (int i = 0; i < max; i++) {
            int va = i < pa.length && !pa[i].trim().isEmpty() ? Integer.parseInt(pa[i]) : 0;
            int vb = i < pb.length && !pb[i].trim().isEmpty() ? Integer.parseInt(pb[i]) : 0;
            int cmp = Integer.compare(va, vb);
            if (cmp != 0) {
                return cmp;
            }
        }
        return a.compareTo(b);
    }
}
