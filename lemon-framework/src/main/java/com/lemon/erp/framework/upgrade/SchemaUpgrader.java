package com.lemon.erp.framework.upgrade;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 数据库升级：启动时按文件名顺序执行 {@code classpath*:db/upgrade/*.sql} 中还没有执行过的脚本，执行记录在 {@code sys_schema_upgrade}。
 * <p>
 * 新建的库由 init.sql 建成最新结构，并在该表中登记了全部脚本，不会重复执行；没有该表的旧库从第一个脚本开始执行。
 * MySQL 的 DDL 不能回滚：某条语句失败时停止启动，修正后重新启动会从该脚本的第一条重新执行，
 * 所以列、索引、表已存在时忽略，要删除的列、索引已不存在时也忽略（上次执行到一半中断），写数据的语句要能重复执行（{@code WHERE NOT EXISTS} 等）。
 * 直接使用 JDBC，不经过租户拦截器，脚本中要自己处理 {@code tenant_id}
 */
@Slf4j
public class SchemaUpgrader {

    static final String LOCATION = "classpath*:db/upgrade/*.sql";
    private static final String TABLE = "sys_schema_upgrade";
    private static final String LOCK = "lemon_schema_upgrade";
    private static final int LOCK_SECONDS = 300;
    /** 表已存在、列已存在、索引已存在：MySQL，及测试用的 H2 */
    private static final Set<Integer> EXISTS_CODES = Set.of(1050, 1060, 1061, 42101, 42121, 42111, 90045);
    /** 要删除的列、索引不存在：MySQL，及测试用的 H2（索引、列） */
    private static final Set<Integer> DROPPED_CODES = Set.of(1091, 42112, 90057, 42122);
    private static final Pattern DROP = Pattern.compile("^ALTER\\s+TABLE\\s+\\S+\\s+DROP\\s+(INDEX|KEY|COLUMN)\\s+\\S+$", Pattern.CASE_INSENSITIVE);

    private final DataSource dataSource;
    private final String location;

    public SchemaUpgrader(DataSource dataSource) {
        this(dataSource, LOCATION);
    }

    SchemaUpgrader(DataSource dataSource, String location) {
        this.dataSource = dataSource;
        this.location = location;
    }

    /** 执行未执行过的脚本，返回本次执行的脚本名称 */
    public List<String> run() {
        try (Connection conn = dataSource.getConnection()) {
            if (!tableExists(conn, "sys_user")) {
                log.info("数据库还没有初始化（没有 sys_user 表），跳过升级，请先执行 sql/init.sql");
                return List.of();
            }
            boolean mysql = "MySQL".equalsIgnoreCase(conn.getMetaData().getDatabaseProductName());
            if (mysql) {
                lock(conn);
            }
            try {
                return upgrade(conn);
            } finally {
                if (mysql) {
                    execute(conn, "SELECT RELEASE_LOCK('" + LOCK + "')");
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("数据库升级失败：" + e.getMessage(), e); // i18n-ignore 启动日志
        }
    }

    private List<String> upgrade(Connection conn) throws SQLException {
        if (!tableExists(conn, TABLE)) {
            execute(conn, "CREATE TABLE " + TABLE + " (script VARCHAR(128) NOT NULL, execute_time DATETIME DEFAULT NULL, PRIMARY KEY (script))");
        }
        Set<String> done = new HashSet<>();
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery("SELECT script FROM " + TABLE)) {
            while (rs.next()) {
                done.add(rs.getString(1));
            }
        }
        List<String> executed = new ArrayList<>();
        for (Resource r : scripts(location)) {
            String name = r.getFilename();
            if (done.contains(name)) {
                continue;
            }
            log.info("执行数据库升级脚本 {}", name);
            for (String sql : statements(r)) {
                try {
                    execute(conn, sql);
                } catch (SQLException e) {
                    if (!applied(sql, e.getErrorCode())) {
                        throw new SQLException("脚本 " + name + " 执行失败：" + e.getMessage() + "；语句：" + sql, e.getSQLState(), e.getErrorCode(), e); // i18n-ignore 启动日志
                    }
                    log.info("已执行过，跳过：{}", e.getMessage());
                }
            }
            try (PreparedStatement ps = conn.prepareStatement("INSERT INTO " + TABLE + " (script, execute_time) VALUES (?, CURRENT_TIMESTAMP)")) {
                ps.setString(1, name);
                ps.executeUpdate();
            }
            executed.add(name);
        }
        return executed;
    }

    /** 语句的结果已经达到：要新增的已存在，或只删除一个列 / 索引的语句要删除的已不存在 */
    private static boolean applied(String sql, int errorCode) {
        return EXISTS_CODES.contains(errorCode) || (DROPPED_CODES.contains(errorCode) && DROP.matcher(sql).matches());
    }

    static List<Resource> scripts(String location) {
        try {
            return Arrays.stream(new PathMatchingResourcePatternResolver().getResources(location))
                    .sorted(Comparator.comparing(Resource::getFilename)).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 按行拆分语句：整行注释（--）忽略，行尾的分号为语句结束 */
    static List<String> statements(Resource r) {
        String script;
        try {
            script = r.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        List<String> list = new ArrayList<>();
        StringBuilder sql = new StringBuilder();
        for (String line : script.split("\\R")) {
            if (line.isBlank() || line.stripLeading().startsWith("--")) {
                continue;
            }
            String text = line.stripTrailing();
            boolean end = text.endsWith(";");
            sql.append(end ? text.substring(0, text.length() - 1) : text).append('\n');
            if (end) {
                list.add(sql.toString().trim());
                sql.setLength(0);
            }
        }
        if (!sql.toString().isBlank()) {
            list.add(sql.toString().trim());
        }
        return list;
    }

    private static void lock(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery("SELECT GET_LOCK('" + LOCK + "', " + LOCK_SECONDS + ")")) {
            if (!rs.next() || rs.getInt(1) != 1) {
                throw new SQLException("等待其他实例升级数据库超时"); // i18n-ignore 启动日志
            }
        }
    }

    private static boolean tableExists(Connection conn, String table) throws SQLException {
        try (ResultSet rs = conn.getMetaData().getTables(conn.getCatalog(), conn.getSchema(), table, new String[]{"TABLE", "BASE TABLE"})) {
            return rs.next();
        }
    }

    private static void execute(Connection conn, String sql) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute(sql);
        }
    }
}
