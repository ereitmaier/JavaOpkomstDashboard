package nl.hjo.opkomst.db;

import nl.hjo.opkomst.model.PlayerAttendance;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.logging.*;

public class DatabaseService {
    private static final Logger LOGGER = Logger.getLogger(DatabaseService.class.getName());
    private static final Path USER_HOME = Path.of(System.getProperty("user.home"));
    private static final Path LOG_FILE = USER_HOME.resolve("opkomst_dashboard.log");
    private static final Path CONFIG_FILE = USER_HOME.resolve(".opkomst_dashboard.properties");

    private static String host;
    private static int port;
    private static String dbName;
    private static String schema;
    private static String url;
    private static String user;
    private static String pass;

    public record TrainingHistoryData(
            List<LocalDate> trainingDates,
            List<PlayerHistory> players
    ) {
        public record PlayerHistory(
                int id,
                String firstName,
                int groupId,
                Map<LocalDate, String> statusByDate
        ) {}
    }

    public record AttendanceChange(
            int id,
            int playerId,
            String firstName,
            int groupId,
            LocalDate activityDate,
            String activityType,
            String status,
            OffsetDateTime recordedAt,
            String comment
    ) {}

    public record AttendanceChangeStat(
            int playerId,
            String firstName,
            int groupId,
            int totalChanges,
            int changesToAbsent,
            int lastMinute24h,
            double avgHoursAfterInitial,
            double maxHoursAfterInitial,
            Double avgHoursBetweenChanges
    ) {}
    
    static {
        setupLogger();
        loadConfig();
    }

    private static void setupLogger() {
        try {
            FileHandler fileHandler = new FileHandler(LOG_FILE.toString(), true);
            fileHandler.setFormatter(new SimpleFormatter());
            LOGGER.addHandler(fileHandler);
            LOGGER.setLevel(Level.ALL);
        } catch (IOException e) {
            System.err.println("Kon logbestand niet aanmaken: " + e.getMessage());
        }
    }

    private static void loadConfig() {
        Properties props = new Properties();

        if (Files.notExists(CONFIG_FILE)) {
            createDefaultConfigFile();
        }

        if (Files.exists(CONFIG_FILE)) {
            try (InputStream in = Files.newInputStream(CONFIG_FILE)) {
                props.load(in);
                LOGGER.log(Level.INFO, "Configuratie geladen uit {0}", CONFIG_FILE);
            } catch (IOException e) {
                LOGGER.log(Level.WARNING, "Kon configuratiebestand niet lezen, val terug op defaults", e);
            }
        }

        host = getSetting(props, "db.host", "HJO_DB_HOST", "192.168.2.46");
        port = Integer.parseInt(getSetting(props, "db.port", "HJO_DB_PORT", "5432"));
        dbName = getSetting(props, "db.name", "HJO_DB_NAME", "hjodb");
        schema = getSetting(props, "db.schema", "HJO_DB_SCHEMA", "hjo");
        user = getSetting(props, "db.user", "HJO_DB_USER", "postgres");
        pass = getSetting(props, "db.pass", "HJO_DB_PASS", "adminpass");

        String connectTimeout = getSetting(props, "db.connectTimeout", "HJO_DB_CONNECT_TIMEOUT", "5");
        String socketTimeout = getSetting(props, "db.socketTimeout", "HJO_DB_SOCKET_TIMEOUT", "10");

        url = String.format(
                "jdbc:postgresql://%s:%d/%s?currentSchema=%s&connectTimeout=%s&socketTimeout=%s",
                host, port, dbName, schema, connectTimeout, socketTimeout
        );
    }

    private static String getSetting(Properties props, String propKey, String envKey, String defaultValue) {
        String envVal = System.getenv(envKey);
        if (envVal != null && !envVal.isBlank()) {
            return envVal.trim();
        }
        String propVal = props.getProperty(propKey);
        if (propVal != null && !propVal.isBlank()) {
            return propVal.trim();
        }
        return defaultValue;
    }

    private static void createDefaultConfigFile() {
        Properties defaults = new Properties();
        defaults.setProperty("db.host", "192.168.2.46");
        defaults.setProperty("db.port", "5432");
        defaults.setProperty("db.name", "hjodb");
        defaults.setProperty("db.schema", "hjo");
        defaults.setProperty("db.user", "postgres");
        defaults.setProperty("db.pass", "adminpass");
        defaults.setProperty("db.connectTimeout", "5");
        defaults.setProperty("db.socketTimeout", "10");

        try (OutputStream out = Files.newOutputStream(CONFIG_FILE, StandardOpenOption.CREATE_NEW)) {
            defaults.store(out, "Databaseconfiguratie voor Opkomst Dashboard");
            LOGGER.log(Level.INFO, "Standaard configuratiebestand aangemaakt op {0}", CONFIG_FILE);
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Kon standaard configuratiebestand niet aanmaken", e);
        }
    }

    private Connection getConnection() throws SQLException {
        LOGGER.log(Level.INFO, "Verbinden met PostgreSQL op {0}:{1} (db: {2}, user: {3})...", new Object[]{host, port, dbName, user});
        try {
            Connection conn = DriverManager.getConnection(url, user, pass);
            LOGGER.info("Databaseverbinding succesvol tot stand gebracht.");
            return conn;
        } catch (SQLException ex) {
            String diagnose = diagnoseSqlException(ex);
            String fullMessage = diagnose + "\n\nTechnische details:\n"
                    + "SQLState: " + ex.getSQLState() + " | Foutcode: " + ex.getErrorCode() + "\n"
                    + "Melding: " + ex.getMessage();

            LOGGER.log(Level.SEVERE, "Databaseverbinding mislukt: " + fullMessage, ex);
            writeCrashDetailToFile(fullMessage, ex);

            throw new SQLException(fullMessage, ex.getSQLState(), ex.getErrorCode(), ex);
        }
    }

    private String diagnoseSqlException(SQLException ex) {
        String state = ex.getSQLState() != null ? ex.getSQLState() : "";
        String msg = ex.getMessage() != null ? ex.getMessage().toLowerCase() : "";

        if (state.startsWith("08") || msg.contains("connection refused") || msg.contains("timed out") || msg.contains("no route to host")) {
            return "Kan de databaseserver (" + host + ":" + port + ") niet bereiken.\n"
                 + "• Controleer of je op hetzelfde netwerk/VPN zit.\n"
                 + "• Controleer of de PostgreSQL-server aan staat en poort " + port + " openstaat.\n"
                 + "• Controleer eventueel de instellingen in: " + CONFIG_FILE;
        }
        if ("28P01".equals(state) || "28000".equals(state) || msg.contains("password authentication failed")) {
            return "Inloggen op de database geweigerd voor gebruiker '" + user + "'.\n"
                 + "• Controleer de gebruikersnaam en het wachtwoord in " + CONFIG_FILE + " of pg_hba.conf.";
        }
        if ("3D000".equals(state)) {
            return "Database '" + dbName + "' bestaat niet op server " + host + ".";
        }
        if ("3F000".equals(state)) {
            return "Schema '" + schema + "' bestaat niet in database '" + dbName + "'.";
        }
        return "Onverwachte databasefout tijdens verbinden met " + host + ".";
    }

    private void writeCrashDetailToFile(String message, Throwable ex) {
        try {
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            String entry = "\n=== [" + timestamp + "] VERBINDINGSFOUT ===\n" + message + "\n";
            Files.writeString(LOG_FILE, entry, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
        }
    }

    public Map<LocalDate, String> loadActivities() throws SQLException {
        Map<LocalDate, String> activities = new TreeMap<>();
        String sql = "SELECT activity_date, activity_type FROM " + schema + ".activities ORDER BY activity_date";

        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                activities.put(rs.getDate("activity_date").toLocalDate(), rs.getString("activity_type"));
            }
            LOGGER.log(Level.INFO, "{0} activiteiten geladen uit database.", activities.size());
        }
        return activities;
    }

    public List<PlayerAttendance> loadAttendance(LocalDate selectedDate) throws SQLException {
        List<PlayerAttendance> list = new ArrayList<>();
        // AANGEPAST: leest nu uit v_current_attendance i.p.v. attendance
        String sql = """
            SELECT p.id, p.first_name, p.group_id, COALESCE(a.status, 'O') AS status
            FROM %s.players p
            LEFT JOIN %s.v_current_attendance a ON p.id = a.player_id AND a.activity_date = ?
            ORDER BY p.group_id, p.first_name
            """.formatted(schema, schema);

        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setDate(1, java.sql.Date.valueOf(selectedDate));
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    list.add(new PlayerAttendance(
                        rs.getInt("id"),
                        rs.getString("first_name"),
                        rs.getInt("group_id"),
                        rs.getString("status")
                    ));
                }
            }
            LOGGER.log(Level.INFO, "{0} speelsters geladen voor datum {1}", new Object[]{list.size(), selectedDate});
        }
        return list;
    }

    public TrainingHistoryData loadTrainingHistory(LocalDate upToDate) throws SQLException {
        List<LocalDate> trainingDates = new ArrayList<>();
        String dateSql = """
            SELECT activity_date
            FROM %s.activities
            WHERE activity_type = 'T' AND activity_date <= ?
            ORDER BY activity_date ASC
            """.formatted(schema);

        try (Connection conn = getConnection()) {
            try (PreparedStatement stmt = conn.prepareStatement(dateSql)) {
                stmt.setDate(1, java.sql.Date.valueOf(upToDate));
                try (ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        trainingDates.add(rs.getDate("activity_date").toLocalDate());
                    }
                }
            }

            Map<Integer, TrainingHistoryData.PlayerHistory> playerMap = new LinkedHashMap<>();
            String playerSql = """
                SELECT id, first_name, group_id
                FROM %s.players
                WHERE group_id IN (1, 2)
                ORDER BY group_id, first_name
                """.formatted(schema);

            try (PreparedStatement stmt = conn.prepareStatement(playerSql);
                 ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    int id = rs.getInt("id");
                    String name = rs.getString("first_name") != null ? rs.getString("first_name").trim() : "";
                    int grp = rs.getInt("group_id");
                    playerMap.put(id, new TrainingHistoryData.PlayerHistory(id, name, grp, new HashMap<>()));
                }
            }

            if (!trainingDates.isEmpty() && !playerMap.isEmpty()) {
                String attSql = """
                    SELECT a.player_id, a.activity_date, COALESCE(a.status, 'O') AS status
                    FROM %s.v_current_attendance a
                    JOIN %s.activities act ON a.activity_date = act.activity_date
                    WHERE act.activity_type = 'T' AND a.activity_date <= ?
                    """.formatted(schema, schema);

                try (PreparedStatement stmt = conn.prepareStatement(attSql)) {
                    stmt.setDate(1, java.sql.Date.valueOf(upToDate));
                    try (ResultSet rs = stmt.executeQuery()) {
                        while (rs.next()) {
                            int pid = rs.getInt("player_id");
                            TrainingHistoryData.PlayerHistory ph = playerMap.get(pid);
                            if (ph != null) {
                                LocalDate dt = rs.getDate("activity_date").toLocalDate();
                                String st = rs.getString("status").trim().toUpperCase();
                                ph.statusByDate().put(dt, st);
                            }
                        }
                    }
                }
            }

            LOGGER.log(Level.INFO, "Trainingshistorie geladen t/m {0}: {1} trainingen, {2} speelsters.",
                    new Object[]{upToDate, trainingDates.size(), playerMap.size()});

            return new TrainingHistoryData(trainingDates, new ArrayList<>(playerMap.values()));
        }
    }

    /**
     * Overloaded methode voor backwards-compatibility als er geen aparte reden wordt meegegeven.
     */
    public void saveAttendance(LocalDate selectedDate, List<PlayerAttendance> players) throws SQLException {
        saveAttendance(selectedDate, players, null);
    }

    /**
     * AANGEPAST: Append-only opslaan. Voegt alleen een record toe als het nieuw is ('initieel')
     * of als de status daadwerkelijk is gewijzigd t.o.v. de laatste status.
     */
    public void saveAttendance(LocalDate selectedDate, List<PlayerAttendance> players, String reason) throws SQLException {
        String selectCurrentSql = """
            SELECT player_id, status
            FROM %s.v_current_attendance
            WHERE activity_date = ?
            """.formatted(schema);

        String insertSql = """
            INSERT INTO %s.attendance (player_id, activity_date, status, comment)
            VALUES (?, ?, ?, ?)
            """.formatted(schema);

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                // 1. Haal huidige bekende statussen voor deze datum op
                Map<Integer, String> currentStatusMap = new HashMap<>();
                try (PreparedStatement selStmt = conn.prepareStatement(selectCurrentSql)) {
                    selStmt.setDate(1, java.sql.Date.valueOf(selectedDate));
                    try (ResultSet rs = selStmt.executeQuery()) {
                        while (rs.next()) {
                            currentStatusMap.put(rs.getInt("player_id"), rs.getString("status").trim().toUpperCase());
                        }
                    }
                }

                // 2. Voeg alleen nieuwe of gewijzigde statussen toe
                int insertCount = 0;
                try (PreparedStatement insStmt = conn.prepareStatement(insertSql)) {
                    for (PlayerAttendance p : players) {
                        String newStatus = p.getStatus().getCode().trim().toUpperCase();
                        String oldStatus = currentStatusMap.get(p.getId());

                        if (oldStatus == null) {
                            insStmt.setInt(1, p.getId());
                            insStmt.setDate(2, java.sql.Date.valueOf(selectedDate));
                            insStmt.setString(3, newStatus);
                            insStmt.setString(4, "initieel");
                            insStmt.addBatch();
                            insertCount++;
                        } else if (!oldStatus.equals(newStatus)) {
                            String comment = "gewijzigd van '" + oldStatus + "' naar '" + newStatus + "'";
                            if (reason != null && !reason.isBlank()) {
                                comment += " - " + reason.trim();
                            }
                            insStmt.setInt(1, p.getId());
                            insStmt.setDate(2, java.sql.Date.valueOf(selectedDate));
                            insStmt.setString(3, newStatus);
                            insStmt.setString(4, comment);
                            insStmt.addBatch();
                            insertCount++;
                        }
                    }
                    if (insertCount > 0) {
                        insStmt.executeBatch();
                    }
                }

                conn.commit();
                LOGGER.log(Level.INFO, "{0} nieuwe/gewijzigde opkomstregels opgeslagen voor {1}", new Object[]{insertCount, selectedDate});
            } catch (SQLException ex) {
                conn.rollback();
                LOGGER.log(Level.SEVERE, "Rollback uitgevoerd bij opslaan opkomst", ex);
                throw ex;
            }
        }
    }

    /**
     * NIEUW: Haalt alle statuswijzigingen op (waar comment != 'initieel') voor het wijzigingen-tabblad.
     */
    public List<AttendanceChange> loadAttendanceChanges() throws SQLException {
        List<AttendanceChange> changes = new ArrayList<>();
        String sql = """
            SELECT a.id, a.player_id, p.first_name, p.group_id,
                   a.activity_date, act.activity_type, a.status,
                   a.recorded_at, a.comment
            FROM %s.attendance a
            JOIN %s.players p ON a.player_id = p.id
            JOIN %s.activities act ON a.activity_date = act.activity_date
            WHERE a.comment IS DISTINCT FROM 'initieel'
            ORDER BY a.recorded_at DESC, a.id DESC
            """.formatted(schema, schema, schema);

        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                changes.add(new AttendanceChange(
                        rs.getInt("id"),
                        rs.getInt("player_id"),
                        rs.getString("first_name"),
                        rs.getInt("group_id"),
                        rs.getDate("activity_date").toLocalDate(),
                        rs.getString("activity_type"),
                        rs.getString("status"),
                        rs.getObject("recorded_at", OffsetDateTime.class),
                        rs.getString("comment")
                ));
            }
            LOGGER.log(Level.INFO, "{0} statuswijzigingen geladen uit database.", changes.size());
        }
        return changes;
    }
    
    public List<AttendanceChangeStat> loadAttendanceChangeStats() throws SQLException {
        List<AttendanceChangeStat> stats = new ArrayList<>();
        String sql = """
            SELECT player_id, speelster, groep, aantal_wijzigingen,
                   wijzigingen_naar_afwezig, last_minute_24u,
                   gem_uren_na_initieel, max_uren_na_initieel,
                   gem_uren_tussen_wijzigingen
            FROM %s.v_attendance_change_stats
            ORDER BY groep, aantal_wijzigingen DESC, last_minute_24u DESC, speelster
            """.formatted(schema);

        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                double betweenVal = rs.getDouble("gem_uren_tussen_wijzigingen");
                Double avgBetween = rs.wasNull() ? null : betweenVal;

                stats.add(new AttendanceChangeStat(
                        rs.getInt("player_id"),
                        rs.getString("speelster"),
                        rs.getInt("groep"),
                        rs.getInt("aantal_wijzigingen"),
                        rs.getInt("wijzigingen_naar_afwezig"),
                        rs.getInt("last_minute_24u"),
                        rs.getDouble("gem_uren_na_initieel"),
                        rs.getDouble("max_uren_na_initieel"),
                        avgBetween
                ));
            }
            LOGGER.log(Level.INFO, "{0} wijzigingsstatistieken geladen uit database.", stats.size());
        }
        return stats;
    }
}