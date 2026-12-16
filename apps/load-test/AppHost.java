import aspire.*;

void main(String[] args) throws Exception {
    var builder = DistributedApplication.CreateBuilder(args);
    // A private console pipe lets the driver run commands without exposing RCON.
    builder.addExecutable("paper", "/bin/sh", ".", new String[] {
        "-c", "echo $$ > paper.pid; exec \"$@\" < commands > console.log 2>&1", "paper",
        System.getProperty("java.home") + "/bin/java",
        "@server.args", "-Xms1G", "-Xmx2G", "-XX:+UseG1GC", "-Duser.timezone=UTC",
        "-Dterminal.jline=false", "-Dterminal.ansi=false", "-jar", "paper.jar", "nogui"
    });
    builder.build().run();
}
