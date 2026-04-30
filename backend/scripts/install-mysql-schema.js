var DriverManager = Java.type("java.sql.DriverManager");
var Files = Java.type("java.nio.file.Files");
var Paths = Java.type("java.nio.file.Paths");
var StandardCharsets = Java.type("java.nio.charset.StandardCharsets");

if (arguments.length < 4) {
    print("Usage: jjs install-mysql-schema.js -- <jdbcUrl> <username> <password> <sqlFile>");
    exit(1);
}

var jdbcUrl = arguments[0];
var username = arguments[1];
var password = arguments[2];
var sqlFile = arguments[3];

Java.type("java.lang.Class").forName("com.mysql.cj.jdbc.Driver");

var sql = new java.lang.String(Files.readAllBytes(Paths.get(sqlFile)), StandardCharsets.UTF_8);
var statements = sql.split(";");
var connection = DriverManager.getConnection(jdbcUrl, username, password);

try {
    for each (var raw in statements) {
        var statementSql = raw.replace(/^\s*--.*$/gm, "").trim();
        if (statementSql.length === 0) {
            continue;
        }
        var statement = connection.createStatement();
        try {
            statement.execute(statementSql);
            print("Executed: " + statementSql.split(/\s+/).slice(0, 6).join(" "));
        } finally {
            statement.close();
        }
    }
} finally {
    connection.close();
}

print("MySQL schema installed.");
