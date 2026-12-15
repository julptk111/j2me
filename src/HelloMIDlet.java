import javax.microedition.midlet.*;
import javax.microedition.lcdui.*;

public class HelloMIDlet extends MIDlet implements CommandListener {
    private Form form;
    private Command exitCmd;

    public void startApp() {
        form = new Form("Hello");
        form.append("Halo dari J2ME!");
        exitCmd = new Command("Keluar", Command.EXIT, 1);
        form.addCommand(exitCmd);
        form.setCommandListener(this);
        Display.getDisplay(this).setCurrent(form);
    }

    public void pauseApp() {}

    public void destroyApp(boolean unconditional) {}

    public void commandAction(Command c, Displayable d) {
        if (c == exitCmd) {
            destroyApp(false);
            notifyDestroyed();
        }
    }
}
