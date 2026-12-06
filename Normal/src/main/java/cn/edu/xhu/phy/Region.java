package cn.edu.xhu.phy;

import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.log4j.Logger;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.PrintWriter;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * @version 1.0
 * @date 2020-2-23 17:08
 */
public class Region {
    private static final Logger logger = Logger.getLogger(Region.class);

    /**
     * 异常计数器
     */
    AtomicInteger errNo = new AtomicInteger();

    // final Charset charset = Charset.forName("gbk");
    final Charset charset = StandardCharsets.UTF_8;

    final Map<String, String[]> areas = new ConcurrentHashMap<>();
    static final String year = "2010";
    static final String pathParent = "C:\\IDEA-Workspace\\china_area\\";
    //     final String pathParent = "C:\\IDEA-Workspace2\\xzqh2\\www.stats.gov.cn\\tjsj\\tjbz\\tjyqhdmhcxhfdm\\";

    static final String path = pathParent + "area_code_" + year + ".csv";
    static final String errPath = path + "error\\";

    /**
     * 大量json文件数据
     */
    Map<String, List<String[]>> codeHtmlAreas = new TreeMap<>();
//     final Map<String, List<String[]>> codeHtmlAreas = new ConcurrentHashMap<>();

    public static void main(String[] args) {
        new Region().run();
    }

    public void run() {
//        this.createErrorDir();
        this.parseHtmlFile();
        // this.objectSave();
        this.printJsonFile();

    }

    public void runLoadAndPrint() {
        // this.objectLoad();
        // 输出json文件
        this.printJsonFile();
    }

    /**
     * 循环所有html文件
     */
    void parseHtmlFile() {
        File fileRead = new File(path);
        String csv = file2String(fileRead);
        String[] arr = csv.split("\n");
        Arrays.asList(arr).forEach(str -> {
            String[] ls = str.split(",");
            if (ls.length == 5) this.addArea(ls[0], ls[1], ls[4], ls[3]);
            else if (ls.length == 4) this.addArea(ls[0], ls[1], "", ls[3]);
            else logger.error(StringUtils.join(ls, ","));
        });
        codeHtmlAreas.values().parallelStream()
            .forEach(ls -> ls.forEach(htmlArr -> htmlArr[3] = codeHtmlAreas.containsKey(htmlArr[0]) ? "1" : "0"));

    }


    /**
     * 输出单条行政区划数据
     */
    void addArea(String code, String name, String cxCode, String parCode) {
        String type = getType(code, cxCode);
        String longParCode = getLongCode(parCode);
        // 添加json文件数据
        List<String[]> htmlAreas = codeHtmlAreas.computeIfAbsent(longParCode, k -> new LinkedList<>());
        htmlAreas.add(new String[]{code, name, type, "", longParCode, getShortCode(code)});
    }

    /**
     * 输出 json文件
     */
    void printJsonFile() {

        codeHtmlAreas.keySet().parallelStream().forEach(par -> {
            List<String[]> ls = codeHtmlAreas.get(par);
            String codeHtmlAreasJson = ls.parallelStream()
                .map(s -> String.format("  [%s,\"%s\",%s,%s]", s[0], s[1], s[2], s[3]))
                .collect(Collectors.joining(",\n", "[\n", "\n]"));
            File jsonFile = new File(String.format("%sjson\\\\%s\\\\%s.json", pathParent, year, par));
            // 输出 json 文件用于web
            this.write(jsonFile, codeHtmlAreasJson);
        });

        String tableName = "xzqh_stats_" + year;
        String sql = "\n" +
            "SET NAMES utf8mb4;\n" +
            "DROP TABLE IF EXISTS `" + tableName + "`;\n" +
            "CREATE TABLE `" + tableName + "`  (\n" +
            "  `id` bigint(11) NOT NULL AUTO_INCREMENT,\n" +
            "  `code` bigint(16) NOT NULL,\n" +
            "  `name` varchar(48) NOT NULL,\n" +
            "  `par` bigint(16) NOT NULL,\n" +
            "  `type` int(11) NOT NULL,\n" +
            "  `has` int(11) NOT NULL,\n" +
            "  PRIMARY KEY (`id`) USING BTREE\n" +
            ") ENGINE = InnoDB AUTO_INCREMENT = 0 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci ROW_FORMAT = Dynamic;\n" +
            "\n";
        File sqlFile = new File(path + tableName + ".sql");
        final PrintWriter sqlWriter;
        try {
            sqlWriter = new PrintWriter(new BufferedWriter(new FileWriter(sqlFile)));
        } catch (IOException e) {
            e.printStackTrace();
            return;
        }
        sqlWriter.print(sql);
        codeHtmlAreas.forEach((par, ls) -> {
            String codeHtmlAreasSql = ls.stream()
                .map(s -> String.format("(null,%s,'%s',%s,%s,%s)", s[5], s[1], s[4], s[2], s[3]))
                .collect(Collectors.joining(",", "INSERT INTO " + tableName + " VALUES", ";\n"));
            // 输出 sql文件 文件用于web
            sqlWriter.print(codeHtmlAreasSql);
        });
        closeStream(sqlWriter);
        logger.info("Json print exit 完成");
    }

    public void write(File file, CharSequence data) {
        try {
            FileUtils.write(file, data, StandardCharsets.UTF_8, false);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void closeStream(Closeable... closeables) {
        for (Closeable closeable : closeables) {
            if (closeable != null) {
                try {
                    closeable.close();
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }
    }

    public String getJsonFilePath(String parCode) {
        return pathParent + "json\\" + year + "\\" + parCode + ".json";
    }

    public String subDir(String name, int s, int e) {
        if (name.length() <= e) return "";
        String dir = name.substring(s, e);
        if ("0".equals(dir) || "00".equals(dir) || "000".equals(dir)) return "";
        return dir;
    }

    public String getShortCode(String code) {
        if (code.endsWith("0000000000")) return code.substring(0, 2);
        if (code.endsWith("00000000")) return code.substring(0, 4);
        if (code.endsWith("000000")) return code.substring(0, 6);
        if (code.endsWith("000")) return code.substring(0, 9);
        return code;
    }

    public String getType(String code, String type) {
        if (code.endsWith("0000000000")) return "1";
        if (code.endsWith("00000000")) return "2";
        if (code.endsWith("000000")) return "3";
        if (code.endsWith("000")) return "4";
        if (StringUtils.isBlank(type)) return "5";
        return type;
    }

    public String getLongCode(String parCode) {
        switch (parCode.length()) {
            case 12:
                return parCode;
            case 9:
                return parCode + "000";
            case 6:
                return parCode + "000000";
            case 4:
                return parCode + "00000000";
            case 2:
                return parCode + "0000000000";
            default:
                return "000000000000";
        }
    }

    public String file2String(File file) {
        try (
            BufferedInputStream inputStream = new BufferedInputStream(new FileInputStream(file))
        ) {
            return new BufferedReader(new InputStreamReader(inputStream, charset)).lines().collect(Collectors.joining("\n"));
        } catch (IOException e) {
            e.printStackTrace();
        }
        return "";
//        return FileUtils.readFileToString(file, charset);
    }

    void objectSave() {
        File file = new File(path + "object.db");
        try (ObjectOutputStream outputStream = new ObjectOutputStream(new BufferedOutputStream(new FileOutputStream(file)))) {
            outputStream.writeObject(codeHtmlAreas);
            outputStream.flush();
            System.out.println("write object success!");
        } catch (IOException e) {
            System.out.println("write object failed");
            e.printStackTrace();
        }
    }

    void objectLoad() {
        File file = new File(path + "object.db");
        try (ObjectInputStream objectInputStream = new ObjectInputStream(new BufferedInputStream(new FileInputStream(file)))) {
            Object o = objectInputStream.readObject();
            codeHtmlAreas = (Map<String, List<String[]>>) o;
            System.out.println("read object success!" + codeHtmlAreas.size());
        } catch (IOException e) {
            System.out.println("read object failed");
            e.printStackTrace();
        } catch (ClassNotFoundException e) {
            e.printStackTrace();
        }
    }

    void createErrorDir() {
        File errDir = new File(errPath);
        if (!errDir.exists()) {
            errDir.mkdir();
        }
    }

    /**
     * 处理异常HTML
     */
    void printErrorInfo(String html, String href, File file) {
        if (!href.equals("index")) {
            System.err.printf("%s %s %s %s \t [HTML CONTENT]: %s  %n",
                errNo.addAndGet(1),
                file.getAbsolutePath().replace(path, ""),
                Thread.currentThread().getName(),
//                    file.delete(),
                file.renameTo(new File(errPath + file.getName())),
                html.replaceAll("[\n\r]", "")
            );
        }
    }

}
