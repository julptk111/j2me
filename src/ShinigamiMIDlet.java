import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Vector;
import javax.microedition.io.Connector;
import javax.microedition.io.HttpConnection;
import javax.microedition.io.file.FileConnection;
import javax.microedition.lcdui.Alert;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Form;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.List;
import javax.microedition.lcdui.TextBox;
import javax.microedition.lcdui.TextField;
import javax.microedition.midlet.MIDlet;
import javax.microedition.rms.RecordStore;
import javax.microedition.rms.RecordStoreException;

public class ShinigamiMIDlet extends MIDlet implements CommandListener {

    // GANTI dengan URL worker-mu, tanpa slash di akhir
    static final String BASE = "https://shinigami-j2me.all123.workers.dev";

    static final int K_LIST = 1;
    static final int K_CHAPTERS = 2;
    static final int K_PAGES = 3;

    // Catat pemuatan kelas sebelum inisialisasi field instance dimulai.
    static {
        log("CLASS_INIT entered");
    }

    Display display;
    Command cmdBack;
    Command cmdNext;
    Command cmdPrev;
    Command cmdOk;
    Command cmdExit;
    Command cmdExportLog;

    List home;
    List mangaList;
    List chapterList;
    TextBox searchBox;
    TextBox resizeBox;
    TextBox logBox;
    Reader reader;

    String listMode;
    String listQuery;
    int listPage;
    boolean listNext;
    Vector mangaIds;
    Vector mangaTitles;

    String curTitle;
    Vector chIds;
    Vector chNames;

    int jobGen;

    public ShinigamiMIDlet() {
        log("CTOR entered");
        try {
            log("CTOR initialize commands");
            cmdBack = new Command("Kembali", Command.BACK, 1);
            cmdNext = new Command("Berikutnya", Command.SCREEN, 2);
            cmdPrev = new Command("Sebelumnya", Command.SCREEN, 3);
            cmdOk = new Command("OK", Command.OK, 1);
            cmdExit = new Command("Keluar", Command.EXIT, 1);
            cmdExportLog = new Command("Ekspor ke /3ds", Command.SCREEN, 2);

            log("CTOR initialize state");
            listMode = "popularity";
            listQuery = "";
            listPage = 1;
            listNext = false;
            mangaIds = new Vector();
            mangaTitles = new Vector();
            curTitle = "";
            chIds = new Vector();
            chNames = new Vector();
            jobGen = 0;
            log("CTOR complete");
        } catch (Throwable e) {
            logException("CTOR CRASH", e);
            if (e instanceof Error) throw (Error) e;
            throw new RuntimeException(e.toString());
        }
    }

    public void startApp() {
        log("START startApp");
        try {
            if (display == null) {
                log("INIT get display");
                display = Display.getDisplay(this);
                log("INIT create home list");
                home = new List("Shinigami", List.IMPLICIT);
                home.append("Populer", null);
                home.append("Terbaru", null);
                home.append("Cari", null);
                home.append("Pengaturan", null);
                home.append("Lihat log", null);
                home.addCommand(cmdExit);
                home.setCommandListener(this);
                log("INIT set current home");
                display.setCurrent(home);
                log("START home displayed");
            } else {
                log("START display already initialized");
                display.setCurrent(home);
            }
        } catch (Throwable e) {
            logException("STARTUP CRASH", e);
            try {
                if (display != null) {
                    Alert a = new Alert("Startup error", getLogText(), null, AlertType.ERROR);
                    a.setTimeout(Alert.FOREVER);
                    display.setCurrent(a);
                }
            } catch (Throwable ignored) {
                logException("ERROR DISPLAY FAILED", ignored);
            }
        }
    }

    public void pauseApp() {
    }

    public void destroyApp(boolean unconditional) {
    }

    // ---------------------------------------------------------- UI events

    public void commandAction(Command c, Displayable d) {
        if (c == cmdExit) {
            destroyApp(false);
            notifyDestroyed();
            return;
        }
        if (d == home) {
            int i = home.getSelectedIndex();
            if (i == 4) {
                logBox = new TextBox("Shinigami startup log", getLogText(), 4000, TextField.ANY);
                logBox.addCommand(cmdExportLog);
                logBox.addCommand(cmdBack);
                logBox.setCommandListener(this);
                display.setCurrent(logBox);
            } else if (i == 3) {
                resizeBox = new TextBox("URL layanan resize", getResizePrefix(), 255, TextField.URL);
                resizeBox.addCommand(cmdOk);
                resizeBox.addCommand(cmdBack);
                resizeBox.setCommandListener(this);
                display.setCurrent(resizeBox);
            } else if (i == 2) {
                searchBox = new TextBox("Cari komik", "", 60, TextField.ANY);
                searchBox.addCommand(cmdOk);
                searchBox.addCommand(cmdBack);
                searchBox.setCommandListener(this);
                display.setCurrent(searchBox);
            } else {
                startList(i == 0 ? "popularity" : "latest", "", 1, home);
            }
        } else if (d == logBox) {
            if (c == cmdExportLog) {
                exportLog();
            } else {
                display.setCurrent(home);
            }
        } else if (d == resizeBox) {
            if (c == cmdOk) {
                saveResizePrefix(resizeBox.getString().trim());
                display.setCurrent(home);
            } else {
                display.setCurrent(home);
            }
        } else if (d == searchBox) {
            if (c == cmdOk) {
                String q = searchBox.getString().trim();
                if (q.length() > 0) {
                    startList("popularity", q, 1, home);
                }
            } else {
                display.setCurrent(home);
            }
        } else if (d == mangaList) {
            if (c == cmdNext) {
                startList(listMode, listQuery, listPage + 1, mangaList);
            } else if (c == cmdPrev) {
                startList(listMode, listQuery, listPage - 1, mangaList);
            } else if (c == cmdBack) {
                display.setCurrent(home);
            } else {
                int i = mangaList.getSelectedIndex();
                curTitle = (String) mangaTitles.elementAt(i);
                Job j = new Job(K_CHAPTERS, mangaList);
                j.id = (String) mangaIds.elementAt(i);
                startJob(j);
            }
        } else if (d == chapterList) {
            if (c == cmdBack) {
                display.setCurrent(mangaList);
            } else {
                int i = chapterList.getSelectedIndex();
                Job j = new Job(K_PAGES, chapterList);
                j.id = (String) chIds.elementAt(i);
                j.title = (String) chNames.elementAt(i);
                startJob(j);
            }
        } else if (d == reader) {
            if (c == cmdBack) {
                reader.stop();
                display.setCurrent(chapterList);
            } else if (c == cmdNext) {
                reader.next();
            } else if (c == cmdPrev) {
                reader.prev();
            }
        }
    }

    void startList(String mode, String query, int page, Displayable back) {
        Job j = new Job(K_LIST, back);
        j.mode = mode;
        j.query = query;
        j.page = page;
        startJob(j);
    }

    void startJob(Job j) {
        jobGen++;
        j.gen = jobGen;
        Form f = new Form("Memuat");
        f.append("Mohon tunggu...");
        f.addCommand(cmdBack);
        f.setCommandListener(new CancelListener(j.back));
        display.setCurrent(f);
        new Thread(j).start();
    }

    void showError(String msg, Displayable back) {
        Alert a = new Alert("Gagal", msg, null, AlertType.ERROR);
        a.setTimeout(Alert.FOREVER);
        display.setCurrent(a, back);
    }

    class CancelListener implements CommandListener {
        Displayable back;

        CancelListener(Displayable back) {
            this.back = back;
        }

        public void commandAction(Command c, Displayable d) {
            jobGen++;
            display.setCurrent(back);
        }
    }

    // ---------------------------------------------------------- background job

    class Job implements Runnable {
        int kind;
        int gen;
        Displayable back;
        String mode = "popularity";
        String query = "";
        int page = 1;
        String id = "";
        String title = "";

        Job(int kind, Displayable back) {
            this.kind = kind;
            this.back = back;
        }

        public void run() {
            log("JOB start kind=" + kind);
            try {
                if (kind == K_LIST) {
                    doList();
                } else if (kind == K_CHAPTERS) {
                    doChapters();
                } else {
                    doPages();
                }
            } catch (Throwable e) {
                logException("JOB crash", e);
                if (gen == jobGen) {
                    String m = e.getMessage();
                    showError(m == null ? e.toString() : m, back);
                }
            }
        }

        void doList() throws IOException {
            String url = BASE + "/list?p=" + page;
            if (query.length() > 0) {
                url = url + "&q=" + enc(query);
            } else {
                url = url + "&s=" + mode;
            }
            Vector ls = fetchLines(url);
            Vector ids = new Vector();
            Vector titles = new Vector();
            boolean next = false;
            for (int i = 0; i < ls.size(); i++) {
                String l = (String) ls.elementAt(i);
                if (l.startsWith("META\t")) {
                    next = l.length() > 5 && l.charAt(5) == '1';
                    continue;
                }
                int t = l.indexOf('\t');
                if (t > 0) {
                    ids.addElement(l.substring(0, t));
                    titles.addElement(l.substring(t + 1));
                }
            }
            if (gen != jobGen) {
                return;
            }
            if (ids.size() == 0) {
                showError("Tidak ada hasil", back);
                return;
            }
            listMode = mode;
            listQuery = query;
            listPage = page;
            listNext = next;
            mangaIds = ids;
            mangaTitles = titles;

            String t = query.length() > 0 ? "Cari: " + query : (mode.equals("latest") ? "Terbaru" : "Populer");
            mangaList = new List(t + " (" + page + ")", List.IMPLICIT);
            for (int i = 0; i < titles.size(); i++) {
                mangaList.append((String) titles.elementAt(i), null);
            }
            if (listNext) {
                mangaList.addCommand(cmdNext);
            }
            if (listPage > 1) {
                mangaList.addCommand(cmdPrev);
            }
            mangaList.addCommand(cmdBack);
            mangaList.setCommandListener(ShinigamiMIDlet.this);
            display.setCurrent(mangaList);
        }

        void doChapters() throws IOException {
            Vector ls = fetchLines(BASE + "/chapters?m=" + id);
            Vector ids = new Vector();
            Vector names = new Vector();
            for (int i = 0; i < ls.size(); i++) {
                String l = (String) ls.elementAt(i);
                int t = l.indexOf('\t');
                if (t > 0 && !l.startsWith("META\t")) {
                    ids.addElement(l.substring(0, t));
                    names.addElement(l.substring(t + 1));
                }
            }
            if (gen != jobGen) {
                return;
            }
            if (ids.size() == 0) {
                showError("Belum ada chapter", back);
                return;
            }
            chIds = ids;
            chNames = names;
            chapterList = new List(curTitle, List.IMPLICIT);
            for (int i = 0; i < names.size(); i++) {
                chapterList.append((String) names.elementAt(i), null);
            }
            chapterList.addCommand(cmdBack);
            chapterList.setCommandListener(ShinigamiMIDlet.this);
            display.setCurrent(chapterList);
        }

        void doPages() throws IOException {
            Vector ls = fetchLines(BASE + "/pages?c=" + id);
            Vector urls = new Vector();
            for (int i = 0; i < ls.size(); i++) {
                String l = (String) ls.elementAt(i);
                if (l.startsWith("http")) {
                    urls.addElement(l);
                }
            }
            if (gen != jobGen) {
                return;
            }
            if (urls.size() == 0) {
                showError("Chapter kosong", back);
                return;
            }
            reader = new Reader(urls);
            reader.addCommand(cmdBack);
            reader.addCommand(cmdNext);
            reader.addCommand(cmdPrev);
            reader.setCommandListener(ShinigamiMIDlet.this);
            display.setCurrent(reader);
            reader.load(0, false);
        }
    }

    // ---------------------------------------------------------- reader

    class Reader extends Canvas {
        Vector urls;
        Vector pageImages = new Vector();
        Vector pageHeights = new Vector();
        int idx = 0;
        int scrollY = 0;
        int totalHeight = 0;
        String msg = "";
        int gen = 0;
        boolean loading = false;
        boolean manualJump = false;
        int downY = 0;
        int lastY = 0;
        boolean moved = false;

        Reader(Vector urls) {
            this.urls = urls;
        }

        void stop() {
            gen++;
            loading = false;
            pageImages.removeAllElements();
            pageHeights.removeAllElements();
            totalHeight = 0;
        }

        void next() {
            if (loading) return;
            int nextIndex = pageImages.size();
            if (nextIndex < urls.size()) {
                manualJump = true;
                loadNext();
            } else if (nextIndex == urls.size()) {
                Alert a = new Alert("Selesai", "Akhir chapter", null, AlertType.INFO);
                a.setTimeout(2000);
                display.setCurrent(a, this);
            }
        }

        void prev() {
            if (pageImages.size() < 2) return;
            int top = 0;
            int target = idx - 1;
            if (target < 0) target = 0;
            for (int i = 0; i < target; i++) {
                top += ((Integer) pageHeights.elementAt(i)).intValue();
            }
            scrollY = top;
            idx = target;
            repaint();
        }

        void load(int i, boolean bottom) {
            gen++;
            pageImages.removeAllElements();
            pageHeights.removeAllElements();
            totalHeight = 0;
            scrollY = 0;
            idx = 0;
            loading = false;
            manualJump = false;
            loadNext();
        }

        void loadNext() {
            int i = pageImages.size();
            if (loading || i >= urls.size()) return;
            loading = true;
            final int g = ++gen;
            msg = "Memuat " + (i + 1) + "/" + urls.size();
            repaint();
            new Thread(new PageLoader(g, (String) urls.elementAt(i), getWidth(), i)).start();
        }

        int pageTop(int page) {
            int top = 0;
            for (int i = 0; i < page && i < pageHeights.size(); i++) {
                top += ((Integer) pageHeights.elementAt(i)).intValue();
            }
            return top;
        }

        void updateIndex() {
            int top = 0;
            for (int i = 0; i < pageHeights.size(); i++) {
                int h = ((Integer) pageHeights.elementAt(i)).intValue();
                if (scrollY < top + h) {
                    idx = i;
                    return;
                }
                top += h;
            }
            if (pageImages.size() > 0) idx = pageImages.size() - 1;
        }

        void scroll(int dy) {
            int max = totalHeight - getHeight();
            if (max < 0) max = 0;
            scrollY += dy;
            if (scrollY < 0) scrollY = 0;
            if (scrollY > max) scrollY = max;
            updateIndex();
            repaint();
            if (!loading && pageImages.size() < urls.size()
                    && scrollY + getHeight() >= totalHeight - 3) {
                loadNext();
            }
        }

        protected void paint(Graphics g) {
            int w = getWidth();
            int h = getHeight();
            g.setColor(0x000000);
            g.fillRect(0, 0, w, h);
            if (pageImages.size() == 0) {
                g.setColor(0xFFFFFF);
                g.setFont(Font.getDefaultFont());
                g.drawString(msg, w / 2, h / 2, Graphics.HCENTER | Graphics.TOP);
            } else {
                int top = 0;
                for (int i = 0; i < pageImages.size(); i++) {
                    Image image = (Image) pageImages.elementAt(i);
                    int y = top - scrollY;
                    if (y < h && y + image.getHeight() > 0) {
                        g.drawImage(image, (w - image.getWidth()) / 2, y,
                                Graphics.TOP | Graphics.LEFT);
                    }
                    top += ((Integer) pageHeights.elementAt(i)).intValue();
                }
                if (loading && scrollY + h >= totalHeight - 3) {
                    g.setColor(0xFFFFFF);
                    g.drawString(msg, w / 2, h - Font.getDefaultFont().getHeight(),
                            Graphics.HCENTER | Graphics.TOP);
                }
            }
            String p = (idx + 1) + "/" + urls.size();
            Font f = Font.getDefaultFont();
            g.setFont(f);
            int sw = f.stringWidth(p) + 6;
            int sh = f.getHeight() + 2;
            g.setColor(0x000000);
            g.fillRect(w - sw, h - sh, sw, sh);
            g.setColor(0xFFFFFF);
            g.drawString(p, w - 3, h - sh + 1, Graphics.TOP | Graphics.RIGHT);
        }

        protected void keyPressed(int k) {
            int a = getGameAction(k);
            int step = getHeight() / 3;
            if (a == Canvas.DOWN) {
                scroll(step);
            } else if (a == Canvas.UP) {
                scroll(-step);
            } else if (a == Canvas.RIGHT || a == Canvas.FIRE) {
                next();
            } else if (a == Canvas.LEFT) {
                prev();
            }
        }

        protected void keyRepeated(int k) {
            int a = getGameAction(k);
            if (a == Canvas.DOWN) {
                scroll(getHeight() / 3);
            } else if (a == Canvas.UP) {
                scroll(-getHeight() / 3);
            }
        }

        protected void pointerPressed(int x, int y) {
            downY = y;
            lastY = y;
            moved = false;
        }

        protected void pointerDragged(int x, int y) {
            if (Math.abs(y - downY) > 8) moved = true;
            scroll(lastY - y);
            lastY = y;
        }

        protected void pointerReleased(int x, int y) {
            if (moved) return;
            int w = getWidth();
            if (x < w / 3) {
                prev();
            } else if (x > w * 2 / 3) {
                next();
            }
        }

        class PageLoader implements Runnable {
            int g;
            String url;
            int w;
            int page;

            PageLoader(int g, String url, int w, int page) {
                this.g = g;
                this.url = url;
                this.w = w;
                this.page = page;
            }

            Image scaleToWidth(Image source, int targetWidth) {
                int sourceWidth = source.getWidth();
                int sourceHeight = source.getHeight();
                if (targetWidth <= 0 || sourceWidth <= targetWidth) {
                    return source;
                }

                int targetHeight = (int) (((long) sourceHeight * targetWidth) / sourceWidth);
                if (targetHeight < 1) targetHeight = 1;

                int[] sourceRow = new int[sourceWidth];
                int[] targetPixels = new int[targetWidth * targetHeight];
                int loadedY = -1;
                for (int y = 0; y < targetHeight; y++) {
                    int sourceY = (int) (((long) y * sourceHeight) / targetHeight);
                    if (sourceY != loadedY) {
                        source.getRGB(sourceRow, 0, sourceWidth, 0, sourceY, sourceWidth, 1);
                        loadedY = sourceY;
                    }
                    int rowOffset = y * targetWidth;
                    for (int x = 0; x < targetWidth; x++) {
                        int sourceX = (int) (((long) x * sourceWidth) / targetWidth);
                        targetPixels[rowOffset + x] = sourceRow[sourceX];
                    }
                }
                return Image.createRGBImage(targetPixels, targetWidth, targetHeight, true);
            }

            public void run() {
                try {
                    byte[] b = fetch(resizeImageUrl(url));
                    Image image = Image.createImage(b, 0, b.length);
                    b = null;
                    Image displayImage = scaleToWidth(image, w);
                    image = null;
                    if (g == gen) {
                        int oldHeight = totalHeight;
                        pageImages.addElement(displayImage);
                        pageHeights.addElement(new Integer(displayImage.getHeight()));
                        totalHeight += displayImage.getHeight();
                        loading = false;
                        if (manualJump) {
                            scrollY = oldHeight;
                            manualJump = false;
                        }
                        updateIndex();
                        msg = "";
                        repaint();
                        if (scrollY + getHeight() >= totalHeight - 3
                                && pageImages.size() < urls.size()) {
                            // Halaman berikutnya hanya diminta setelah pengguna mencapai ujung.
                        }
                    }
                } catch (Throwable e) {
                    if (g == gen) {
                        loading = false;
                        String m = e.getMessage();
                        msg = "Gagal: " + (m == null ? e.toString() : m);
                        repaint();
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------- helpers

    // Crash/startup log disimpan di RMS agar tetap ada setelah MIDlet crash.
    static void log(String message) {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore("ShinigamiLog", true);
            String old = "";
            if (rs.getNumRecords() > 0) {
                old = new String(rs.getRecord(1), "UTF-8");
            }
            String line = System.currentTimeMillis() + " " + message + "\n";
            String all = old + line;
            if (all.length() > 3800) all = all.substring(all.length() - 3800);
            byte[] data = all.getBytes("UTF-8");
            if (rs.getNumRecords() > 0) rs.setRecord(1, data, 0, data.length);
            else rs.addRecord(data, 0, data.length);
            // Mirror each startup event to shared storage immediately, not via the UI.
            writeLogFile(line);
        } catch (Throwable ignored) {
        } finally {
            if (rs != null) try { rs.closeRecordStore(); } catch (Throwable ignored) { }
        }
    }

    static void writeLogFile(String line) {
        FileConnection dir = null;
        FileConnection file = null;
        OutputStream out = null;
        try {
            dir = (FileConnection) Connector.open("file:///storage/emulated/0/3ds/", Connector.READ_WRITE);
            if (!dir.exists()) dir.mkdir();
            file = (FileConnection) Connector.open(
                "file:///storage/emulated/0/3ds/shinigami-crash.log", Connector.READ_WRITE);
            if (!file.exists()) file.create();
            out = file.openOutputStream(file.fileSize());
            out.write(line.getBytes("UTF-8"));
            out.flush();
        } catch (Throwable ignored) {
            // RMS remains the fallback if Android/J2ME denies shared-storage access.
        } finally {
            if (out != null) try { out.close(); } catch (Throwable ignored) { }
            if (file != null) try { file.close(); } catch (Throwable ignored) { }
            if (dir != null) try { dir.close(); } catch (Throwable ignored) { }
        }
    }

    void logException(String label, Throwable e) {
        // CLDC/MIDP tidak menyediakan StackTraceElement/getStackTrace().
        // Simpan jenis exception dan pesan agar tetap kompatibel dengan Java ME.
        String detail = label + ": " + e.toString();
        String message = e.getMessage();
        if (message != null && message.length() > 0 && !message.equals(e.toString())) {
            detail = detail + " | " + message;
        }
        log(detail);
    }

    void exportLog() {
        FileConnection dir = null;
        FileConnection file = null;
        OutputStream out = null;
        try {
            dir = (FileConnection) Connector.open("file:///storage/emulated/0/3ds/", Connector.READ_WRITE);
            if (!dir.exists()) dir.mkdir();
            file = (FileConnection) Connector.open(
                "file:///storage/emulated/0/3ds/shinigami-crash.log", Connector.READ_WRITE);
            if (!file.exists()) file.create();
            out = file.openOutputStream();
            byte[] data = getLogText().getBytes("UTF-8");
            out.write(data);
            out.flush();
            Alert a = new Alert("Log diekspor", "Tersimpan: /storage/emulated/0/3ds/shinigami-crash.log",
                null, AlertType.INFO);
            a.setTimeout(Alert.FOREVER);
            display.setCurrent(a, logBox);
        } catch (Throwable e) {
            logException("LOG EXPORT FAILED", e);
            Alert a = new Alert("Gagal ekspor log", e.toString(), null, AlertType.ERROR);
            a.setTimeout(Alert.FOREVER);
            display.setCurrent(a, logBox);
        } finally {
            if (out != null) try { out.close(); } catch (Throwable ignored) { }
            if (file != null) try { file.close(); } catch (Throwable ignored) { }
            if (dir != null) try { dir.close(); } catch (Throwable ignored) { }
        }
    }

    String getLogText() {
        RecordStore rs = null;
        String result = "Belum ada log.";
        try {
            rs = RecordStore.openRecordStore("ShinigamiLog", true);
            if (rs.getNumRecords() > 0) {
                byte[] data = rs.getRecord(1);
                result = new String(data, "UTF-8");
            }
        } catch (Throwable error) {
            result = "Tidak dapat membaca log: " + error.toString();
        }
        closeRecordStoreQuietly(rs);
        return result;
    }

    // Prefix URL resize disimpan permanen di RecordStore.
    String getResizePrefix() {
        RecordStore rs = null;
        String result = "";
        try {
            rs = RecordStore.openRecordStore("ShinigamiSettings", true);
            if (rs.getNumRecords() > 0) {
                byte[] data = rs.getRecord(1);
                result = new String(data, "UTF-8");
            }
        } catch (Exception ignored) {
            // Gunakan prefix kosong jika pengaturan belum tersedia atau gagal dibaca.
        }
        closeRecordStoreQuietly(rs);
        return result;
    }

    // Pisahkan penanganan exception penutupan agar tidak memakai ulang slot lokal
    // yang menyimpan String hasil kedua method di atas.
    static void closeRecordStoreQuietly(RecordStore rs) {
        if (rs != null) {
            try {
                rs.closeRecordStore();
            } catch (Throwable ignored) {
            }
        }
    }

    void saveResizePrefix(String value) {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore("ShinigamiSettings", true);
            byte[] b = value.getBytes("UTF-8");
            if (rs.getNumRecords() > 0) {
                rs.setRecord(1, b, 0, b.length);
            } else {
                rs.addRecord(b, 0, b.length);
            }
        } catch (Exception e) {
            showError("Gagal menyimpan pengaturan: " + e.toString(), home);
        } finally {
            if (rs != null) {
                try { rs.closeRecordStore(); } catch (Exception e) { }
            }
        }
    }

    String resizeImageUrl(String original) {
        String prefix = getResizePrefix();
        if (prefix.length() == 0) {
            return original;
        }
        return prefix + enc(original);
    }

    static byte[] fetch(String url) throws IOException {
        HttpConnection hc = null;
        InputStream in = null;
        try {
            hc = (HttpConnection) Connector.open(url);
            hc.setRequestMethod(HttpConnection.GET);
            int code = hc.getResponseCode();
            if (code != 200) {
                throw new IOException("HTTP " + code);
            }
            in = hc.openInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                bo.write(buf, 0, n);
            }
            return bo.toByteArray();
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (IOException e) {
                }
            }
            if (hc != null) {
                try {
                    hc.close();
                } catch (IOException e) {
                }
            }
        }
    }

    static Vector fetchLines(String url) throws IOException {
        Vector v = lines(new String(fetch(url), "UTF-8"));
        if (v.size() > 0 && ((String) v.elementAt(0)).startsWith("ERR")) {
            throw new IOException((String) v.elementAt(0));
        }
        return v;
    }

    static Vector lines(String s) {
        Vector v = new Vector();
        int i = 0;
        int n = s.length();
        while (i < n) {
            int j = s.indexOf('\n', i);
            if (j < 0) {
                j = n;
            }
            String l = s.substring(i, j);
            if (l.length() > 0 && l.charAt(l.length() - 1) == '\r') {
                l = l.substring(0, l.length() - 1);
            }
            if (l.length() > 0) {
                v.addElement(l);
            }
            i = j + 1;
        }
        return v;
    }

    static String enc(String s) {
        try {
            byte[] b = s.getBytes("UTF-8");
            StringBuffer sb = new StringBuffer();
            String hex = "0123456789ABCDEF";
            for (int i = 0; i < b.length; i++) {
                int c = b[i] & 255;
                if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                        || c == '-' || c == '_' || c == '.') {
                    sb.append((char) c);
                } else {
                    sb.append('%');
                    sb.append(hex.charAt(c >> 4));
                    sb.append(hex.charAt(c & 15));
                }
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
