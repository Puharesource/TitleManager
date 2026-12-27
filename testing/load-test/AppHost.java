import aspire.*;

void main(String[] args) throws Exception {
    var builder = DistributedApplication.CreateBuilder(args);
    // A private console pipe lets the driver run commands without exposing RCON.
    builder.addExecutable("paper", "/bin/sh", ".", new String[] {
        "-c", "echo $$ > paper.pid; exec \"$@\" < commands > console.log 2>&1", "paper",
        System.getProperty("java.home") + "/bin/java",
        "-Xms1G", "-Xmx2G", "@server.args", "-XX:+UseG1GC", "-Duser.timezone=UTC",
        "-Dterminal.jline=false", "-Dterminal.ansi=false", "-jar", "paper.jar", "nogui"
    });
    builder.addExecutable("clients", "/bin/sh", ".", new String[] {
        "-c", "echo $$ > clients.pid; exec \"$@\" > clients.log 2>&1", "clients",
        System.getProperty("java.home") + "/bin/java",
        "-Xmx1G", "-cp", "../install/load-test/lib/*", "QuickKt"
    });
    builder.build().run();
}
