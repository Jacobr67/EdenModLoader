package edenmod.gamecode;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import net.osaris.alchemist.i.a.c;

import java.util.ArrayList;
import java.util.List;

/** In-game mod menu window, drawn with the game's own panel and buttons (same look as the game's own windows). */
public class ModMenuUI extends net.osaris.alchemist.i.l {
    private static final Color ON = new Color(0.45f, 1f, 0.45f, 1f), OFF = new Color(1f, 0.5f, 0.45f, 1f), WAIT = new Color(1f, 0.85f, 0.3f, 1f);
    private c panel, line, close, hint, msg;
    private final List<c> rows = new ArrayList<>();
    private final List<String> ids = new ArrayList<>();
    private String message = "";

    private static float scale() {
        return Math.min(net.osaris.alchemist.u.n() / 1080.0f * 100.0f, net.osaris.alchemist.u.m() / 1920.0f * 100.0f);
    }

    @Override
    public void c() {
        panel = new c("Eden Mods", 0f, 0f, 9.0f, 7.4f);
        panel.texture = net.osaris.alchemist.u.cL;
        panel.alignH = 1; panel.alignV = 1;
        panel.textOffsetY = 6.6f;
        line = new c("", 0f, 2.75f, 3.0f, 0.025f);
        line.texture = net.osaris.alchemist.j_K.am;
        line.alignH = 1; line.alignV = 1;
        close = new c("Close", 0f, -3.0f, 2.6f, 0.64f);
        close.setToButton(false);
        close.alignH = 1; close.alignV = 1;
        hint = new c("Click a mod to switch it on/off. " + edenmod.loader.Config.menuKeyLabel() + " or Esc closes. Chat: /mods", 0f, -2.35f, 8.4f, 0.5f);
        hint.alignH = 1; hint.alignV = 1;
        hint.textSize = hint.textSize * 0.75f;
        msg = new c("", 0f, -1.85f, 8.4f, 0.5f);
        msg.alignH = 1; msg.alignV = 1;
        msg.textSize = msg.textSize * 0.8f;
        msg.textColor = WAIT;
        refresh();
    }

    private void refresh() {
        rows.clear(); ids.clear();
        List<String[]> rs = edenmod.loader.ModControl.rows();
        float y = 2.05f;
        for (String[] r : rs) {
            if (rows.size() >= 6) break;
            String st = r[3];
            String tag = st.equals("on") ? "ON" : st.equals("off") ? "OFF" : st.equals("failed") ? "FAILED"
                    : st.equals("restart-on") ? "ON after restart" : "OFF (needs restart)";
            c b = new c(r[1] + "  " + r[2] + "   [" + tag + "]", 0f, y, 8.2f, 0.6f);
            b.setToButton(false);
            b.alignH = 1; b.alignV = 1;
            b.textColor = st.equals("on") ? ON : st.equals("off") || st.equals("failed") ? OFF : WAIT;
            rows.add(b); ids.add(r[0]);
            y -= 0.68f;
        }
        if (rows.isEmpty()) message = "No mods installed in C:\\EdenMods\\mods";
        msg.text = message;
    }

    @Override
    public void a(float f, SpriteBatch sb, ModelBatch mb, float f3, BitmapFont font) {
        if (panel == null) return;
        sb.begin();
        panel.draw(f, sb, mb, f3, font);
        line.draw(f, sb, mb, f3, font);
        for (c b : rows) b.draw(f, sb, mb, f3, font);
        msg.draw(f, sb, mb, f3, font);
        hint.draw(f, sb, mb, f3, font);
        close.draw(f, sb, mb, f3, font);
        sb.end();
    }

    @Override
    public void b() {}

    @Override
    public boolean touchUp(int x, int y, int pointer, int button) {
        if (button == 0 && panel != null) {
            float s = scale();
            if (close.isInside(x, y, s)) { e(); return true; }
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).isInside(x, y, s)) {
                    message = edenmod.loader.ModControl.toggle(ids.get(i));
                    refresh();
                    return true;
                }
            }
        }
        return net.osaris.alchemist.i.fi.a(x, y, pointer, button) || super.touchUp(x, y, pointer, button);
    }

    @Override
    public boolean mouseMoved(int x, int y) {
        net.osaris.alchemist.i.fi.a(x, y);
        if (panel == null) return false;
        float s = scale();
        close.onHover(x, y, s);
        for (c b : rows) b.onHover(x, y, s);
        return super.mouseMoved(x, y);
    }
}
