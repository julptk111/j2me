import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Vector;
import javax.microedition.io.Connector;
import javax.microedition.io.HttpConnection;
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

public class ShinigamiMIDlet extends MIDlet implements CommandListener {

    // GANTI dengan URL worker-mu, tanpa slash di akhir
    static final String BASE = "https://shinigami-j2me.all123.workers.dev";

    static final int K_LIST = 1;
    static final int K_CHAPTERS = 2;
    static final int K_PAGES = 3;

    Display display;
    Command cmdBack = new Command("Kembali", Command.BACK, 1);
    Command cmdNext = new Command("Berikutnya", Command.SCREEN, 2);
    Command cmdPrev = new Command("Sebelumnya", Command.SCREEN, 3);
    Command cmdOk = new Command("OK", Command.OK, 1);
    Command cmdExit = new Command("Keluar", Command.EXIT, 1);

    List home;
    List mangaList;
    List chapterList;
    TextBox searchBox;
    Reader reader;

    String listMode = "popularity";
    String listQuery = "";
    int listPage = 1;
    boolean listNext = false;
    Vector mangaIds = new Vector();
    Vector mangaTitles = new Vector();

    String curTitle = "";
    Vector chIds = new Vector();
    Vector chNames = new Vector();

    int jobGen = 0;

    public void startApp() {
        if (display == null) {
            display = Display.getDisplay(this);
            home = new List("Shinigami", List.IMPLICIT);
            home.append("Populer", null);
            home.append("Terbaru", null);
            home.append("Cari", null);
            home.addCommand(cmdExit);
            home.setCommandListener(this);
            display.setCurrent(home);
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
            if (i == 2) {
                searchBox = new TextBox("Cari komik", "", 60, TextField.ANY);
                searchBox.addCommand(cmdOk);
                searchBox.addCommand(cmdBack);
                searchBox.setCommandListener(this);
                display.setCurrent(searchBox);
            } else {
                startList(i == 0 ? "popularity" : "latest", "", 1, home);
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
            try {
                if (kind == K_LIST) {
                    doList();
                } else if (kind == K_CHAPTERS) {
                    doChapters();
                } else {
                    doPages();
                }
            } catch (Throwable e) {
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
        int idx = 0;
        Image img = null;
        int off = 0;
        String msg = "";
        int gen = 0;
        int downX = 0;
        int downY = 0;
        int lastY = 0;
        boolean moved = false;

        Reader(Vector urls) {
            this.urls = urls;
        }

        void stop() {
            gen++;
            img = null;
        }

        void next() {
            if (idx + 1 < urls.size()) {
                load(idx + 1, false);
            } else {
                Alert a = new Alert("Selesai", "Akhir chapter", null, AlertType.INFO);
                a.setTimeout(2000);
                display.setCurrent(a, this);
            }
        }

        void prev() {
            if (idx > 0) {
                load(idx - 1, true);
            }
        }

        void load(int i, boolean bottom) {
            idx = i;
            gen++;
            img = null;
            off = 0;
            msg = "Memuat " + (i + 1) + "/" + urls.size();
            repaint();
            new Thread(new PageLoader(gen, (String) urls.elementAt(i), getWidth(), bottom)).start();
        }

        int maxOff() {
            if (img == null) {
                return 0;
            }
            int m = img.getHeight() - getHeight();
            return m < 0 ? 0 : m;
        }

        void scroll(int dy) {
            int o = off + dy;
            if (o < 0) {
                o = 0;
            }
            if (o > maxOff()) {
                o = maxOff();
            }
            off = o;
            repaint();
        }

        protected void paint(Graphics g) {
            int w = getWidth();
            int h = getHeight();
            g.setColor(0x000000);
            g.fillRect(0, 0, w, h);
            if (img != null) {
                g.drawImage(img, (w - img.getWidth()) / 2, -off, Graphics.TOP | Graphics.LEFT);
            } else {
                g.setColor(0xFFFFFF);
                g.setFont(Font.getDefaultFont());
                g.drawString(msg, w / 2, h / 2, Graphics.HCENTER | Graphics.TOP);
            }
            String s = (idx + 1) + "/" + urls.size();
            Font f = Font.getDefaultFont();
            g.setFont(f);
            int sw = f.stringWidth(s) + 6;
            int sh = f.getHeight() + 2;
            g.setColor(0x000000);
            g.fillRect(w - sw, h - sh, sw, sh);
            g.setColor(0xFFFFFF);
            g.drawString(s, w - 3, h - sh + 1, Graphics.TOP | Graphics.RIGHT);
        }

        protected void keyPressed(int k) {
            int a = getGameAction(k);
            int step = getHeight() / 3;
            if (a == Canvas.DOWN) {
                if (img != null && off >= maxOff()) {
                    next();
                } else {
                    scroll(step);
                }
            } else if (a == Canvas.UP) {
                if (img != null && off <= 0) {
                    prev();
                } else {
                    scroll(-step);
                }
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
            downX = x;
            downY = y;
            lastY = y;
            moved = false;
        }

        protected void pointerDragged(int x, int y) {
            if (Math.abs(y - downY) > 8) {
                moved = true;
            }
            scroll(lastY - y);
            lastY = y;
        }

        protected void pointerReleased(int x, int y) {
            if (moved) {
                return;
            }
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
            boolean bottom;

            PageLoader(int g, String url, int w, boolean bottom) {
                this.g = g;
                this.url = url;
                this.w = w;
                this.bottom = bottom;
            }

            public void run() {
                try {
                    byte[] b = fetch(url);
                    Image src = Image.createImage(b, 0, b.length);
                    b = null;
                    Image f = fit(src, w);
                    src = null;
                    if (g == gen) {
                        img = f;
                        off = bottom ? maxOff() : 0;
                        repaint();
                    }
                } catch (Throwable e) {
                    if (g == gen) {
                        String m = e.getMessage();
                        msg = "Gagal: " + (m == null ? e.toString() : m);
                        repaint();
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------- helpers

    // Perkecil gambar ke lebar W dengan rata-rata piksel (box filter).
    // Diproses per baris supaya memori kecil.
    static Image fit(Image src, int W) {
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= W) {
            return src;
        }
        int nh = h * W / w;
        if (nh < 1) {
            nh = 1;
        }
        Image dst = Image.createImage(W, nh);
        Graphics g = dst.getGraphics();
        int[] row = new int[w];
        int[] sr = new int[W];
        int[] sg = new int[W];
        int[] sb = new int[W];
        int[] out = new int[W];
        for (int y = 0; y < nh; y++) {
            int y0 = y * h / nh;
            int y1 = (y + 1) * h / nh;
            if (y1 <= y0) {
                y1 = y0 + 1;
            }
            if (y1 > h) {
                y1 = h;
            }
            for (int x = 0; x < W; x++) {
                sr[x] = 0;
                sg[x] = 0;
                sb[x] = 0;
            }
            for (int sy = y0; sy < y1; sy++) {
                src.getRGB(row, 0, w, 0, sy, w, 1);
                for (int x = 0; x < W; x++) {
                    int x0 = x * w / W;
                    int x1 = (x + 1) * w / W;
                    if (x1 <= x0) {
                        x1 = x0 + 1;
                    }
                    if (x1 > w) {
                        x1 = w;
                    }
                    for (int sx = x0; sx < x1; sx++) {
                        int p = row[sx];
                        sr[x] += (p >> 16) & 255;
                        sg[x] += (p >> 8) & 255;
                        sb[x] += p & 255;
                    }
                }
            }
            int cy = y1 - y0;
            for (int x = 0; x < W; x++) {
                int x0 = x * w / W;
                int x1 = (x + 1) * w / W;
                if (x1 <= x0) {
                    x1 = x0 + 1;
                }
                if (x1 > w) {
                    x1 = w;
                }
                int cnt = (x1 - x0) * cy;
                out[x] = 0xFF000000 | ((sr[x] / cnt) << 16) | ((sg[x] / cnt) << 8) | (sb[x] / cnt);
            }
            g.drawRGB(out, 0, W, 0, y, W, 1, false);
        }
        return dst;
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
