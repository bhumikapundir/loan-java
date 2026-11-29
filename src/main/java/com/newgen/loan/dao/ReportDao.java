package com.newgen.loan.dao;

import com.newgen.loan.config.DbConnection;
import com.newgen.loan.util.AmountFormatter;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ReportDao {

    public record Table(List<String> headers, List<List<String>> rows) { }

    private static final Map<String, String> QUERIES = new LinkedHashMap<>();

    static {
        try (InputStream in = ReportDao.class.getClassLoader()
                .getResourceAsStream("reports.sql")) {
            if (in == null) {
                throw new IllegalStateException("reports.sql not found in src/main/resources");
            }
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            String name = null;
            StringBuilder sql = new StringBuilder();
            for (String line : text.split("\\R")) {
                String t = line.trim();
                if (t.startsWith("-- name:")) {
                    save(name, sql);
                    name = t.substring("-- name:".length()).trim();
                    sql = new StringBuilder();
                } else if (!t.startsWith("--")) {
                    sql.append(line).append('\n');
                }
            }
            save(name, sql);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read reports.sql", e);
        }
    }

    private static void save(String name, StringBuilder sql) {
        if (name != null && !sql.toString().isBlank()) {
            QUERIES.put(name, sql.toString().trim());
        }
    }

    public Table run(String name, Object... params) throws SQLException {
        String sql = QUERIES.get(name);
        if (sql == null) {
            throw new IllegalArgumentException("Unknown report: " + name);
        }
        try (Connection conn = DbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                Object p = params[i];
                if (p instanceof LocalDate d) {
                    ps.setDate(i + 1, java.sql.Date.valueOf(d));
                } else if (p instanceof Integer n) {
                    ps.setInt(i + 1, n);
                } else {
                    ps.setString(i + 1, String.valueOf(p));
                }
            }
            try (ResultSet rs = ps.executeQuery()) {
                ResultSetMetaData md = rs.getMetaData();
                int cols = md.getColumnCount();
                List<String> headers = new ArrayList<>();
                for (int c = 1; c <= cols; c++) {
                    headers.add(md.getColumnLabel(c));
                }
                List<List<String>> rows = new ArrayList<>();
                while (rs.next()) {
                    List<String> row = new ArrayList<>();
                    for (int c = 1; c <= cols; c++) {
                        Object v = rs.getObject(c);
                        row.add(v == null ? "-"
                                : v instanceof BigDecimal b ? AmountFormatter.format(b)
                                : v.toString());
                    }
                    rows.add(row);
                }
                return new Table(headers, rows);
            }
        }
    }
}