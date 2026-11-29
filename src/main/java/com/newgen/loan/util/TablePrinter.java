package com.newgen.loan.util;

import com.newgen.loan.dao.ReportDao;

import java.util.List;

public class TablePrinter {

    public static void print(ReportDao.Table t) {
        if (t.rows().isEmpty()) {
            System.out.println("(no rows)");
            return;
        }
        int n = t.headers().size();
        int[] w = new int[n];
        for (int i = 0; i < n; i++) {
            w[i] = t.headers().get(i).length();
        }
        for (List<String> row : t.rows()) {
            for (int i = 0; i < n; i++) {
                w[i] = Math.max(w[i], row.get(i).length());
            }
        }
        printRow(t.headers(), w);
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < n; i++) {
            line.append("-".repeat(w[i]));
            if (i < n - 1) {
                line.append("-+-");
            }
        }
        System.out.println(line);
        for (List<String> row : t.rows()) {
            printRow(row, w);
        }
        System.out.println(t.rows().size() + " row(s)");
    }

    private static void printRow(List<String> cells, int[] w) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < w.length; i++) {
            sb.append(String.format("%-" + w[i] + "s", cells.get(i)));
            if (i < w.length - 1) {
                sb.append(" | ");
            }
        }
        System.out.println(sb);
    }
}