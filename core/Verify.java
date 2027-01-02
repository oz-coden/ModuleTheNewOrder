import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Run from the project root with java core/Verify.java, or inside core with java Verify.java. */
class Verify {
    static void run(String name, String... args) throws Exception {
        var cmd = new ArrayList<String>();
        cmd.add(Path.of(System.getProperty("java.home"),"bin",
                name+(java.io.File.separatorChar=='\\'?".exe":"")).toString());
        cmd.addAll(List.of(args));
        if (new ProcessBuilder(cmd).inheritIO().start().waitFor()!=0) throw new IOException(name+" failed");
    }
    static void compile(Path root, Path out, Path classpath) throws Exception {
        var args = new ArrayList<>(List.of("--release","17","--limit-modules","java.base",
                "-encoding","UTF-8","-proc:none","-cp",classpath.toString(),"-d",out.toString()));
        try(var files=Files.walk(root)) {
            files.filter(p->p.toString().endsWith(".java")).sorted().map(Path::toString).forEach(args::add);
        }
        run("javac",args.toArray(String[]::new));
    }
    public static void main(String[] args) throws Exception {
        Path core=Files.exists(Path.of("core/Verify.java"))?Path.of("core"):Path.of(".");
        Path build=Files.createDirectories(core.resolve("build"));
        Path work=Files.createTempDirectory(build,"verify-");
        try {
            Path classes=Files.createDirectory(work.resolve("main")), tests=Files.createDirectory(work.resolve("test"));
            Path jar=work.resolve("mtno-core.jar");
            compile(core.resolve("src/main/java"),classes,classes);
            run("jar","--create","--file",jar.toString(),"-C",classes.toString(),".",
                    "-C",core.resolve("src/main/resources").toString(),".");
            run("jdeps","--print-module-deps",jar.toString());
            compile(core.resolve("src/test/java"),tests,jar);
            for(String test:List.of("CoreTest","ModuleFlowTest","BufferLimitTest","IndustryTest","ProductionPlanTest","OrderQuoteTest","JobGraphTest","JobRunTest","IndustrialPlanTest","TuningTest")){
                run("java","-Xmx96m","--limit-modules","java.base","-cp",jar+java.io.File.pathSeparator+tests,
                        test.equals("TuningTest")?test:"com.oz_coden.mtno."+test);
            }
            Files.move(jar,build.resolve("mtno-core.jar"),StandardCopyOption.REPLACE_EXISTING);
        } finally {
            try(var files=Files.walk(work)){
                for(Path path:files.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }
}
