package edenmod.gamecode;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import net.osaris.alchemist.i.a.c;

import java.util.ArrayList;
import java.util.List;

/** In-game mod menu window, drawn with the game's own panel and buttons (same look as the game's own windows). */
public class ModMenuUI extends net.osaris.alchemist.i.m {
    private static final Color ON = new Color(0.45f, 1f, 0.45f, 1f), OFF = new Color(1f, 0.5f, 0.45f, 1f), WAIT = new Color(1f, 0.85f, 0.3f, 1f);
    private static final int VISIBLE = 6;
    private static final float ROW_Y0 = 2.05f, ROW_DY = 0.68f;
    private static final int KEY_LEFT = 21, KEY_RIGHT = 22, KEY_HOME = 3, KEY_END = 123;
    private static final int KEY_PAGE_UP = 92, KEY_PAGE_DOWN = 93, KEY_LBRACKET = 71, KEY_RBRACKET = 72;

    private c panel, line, close, hint, msg, count, prev, next;
    private final List<c> rows = new ArrayList<>();
    private final List<String> ids = new ArrayList<>();
    private String message = "";
    private int page, total;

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
        count = new c("", 0f, 2.52f, 4.6f, 0.38f);
        count.alignH = 1; count.alignV = 1;
        count.textSize = count.textSize * 0.7f;
        prev = new c("Prev", -3.4f, 2.52f, 1.4f, 0.40f);
        prev.setToButton(false);
        prev.alignH = 1; prev.alignV = 1;
        next = new c("Next", 3.4f, 2.52f, 1.4f, 0.40f);
        next.setToButton(false);
        next.alignH = 1; next.alignV = 1;
        refresh();
    }

    private int pageCount() { return Math.max(1, (total + VISIBLE - 1) / VISIBLE); }

    private void turn(int delta) {
        int n = page + delta;
        if (n < 0) n = 0;
        int last = pageCount() - 1;
        if (n > last) n = last;
        if (n == page) return;
        page = n;
        refresh();
    }

    private void refresh() {
        rows.clear(); ids.clear();
        List<String[]> rs = edenmod.loader.ModControl.rows();
        total = rs.size();
        int last = pageCount() - 1;
        if (page > last) page = last;
        if (page < 0) page = 0;
        int start = page * VISIBLE;
        int shown = Math.min(VISIBLE, Math.max(0, total - start));
        for (int i = 0; i < shown; i++) {
            String[] r = rs.get(start + i);
            String st = r[3];
            String tag = st.equals("on") ? "ON" : st.equals("off") ? "OFF" : st.equals("failed") ? "FAILED"
                    : st.equals("restart-on") ? "ON after restart" : "OFF (needs restart)";
            c b = new c(r[1] + "  " + r[2] + "   [" + tag + "]", 0f, ROW_Y0 - i * ROW_DY, 8.2f, 0.6f);
            b.setToButton(false);
            b.alignH = 1; b.alignV = 1;
            b.textColor = st.equals("on") ? ON : st.equals("off") || st.equals("failed") ? OFF : WAIT;
            rows.add(b); ids.add(r[0]);
        }
        if (rows.isEmpty()) message = "No mods installed in C:\\EdenMods\\mods";
        msg.text = message;
        boolean pager = total > VISIBLE;
        if (pager) {
            int a = start + 1, b = start + shown;
            count.text = "Page " + (page + 1) + " / " + pageCount() + "    " + a + "–" + b + " of " + total + " mods";
            count.visible = true;
            prev.visible = next.visible = true;
            prev.text = "Prev";
            next.text = "Next";
            hint.text = "Click a mod to switch it on/off. Prev/Next, arrows or Page keys to change page. " + edenmod.loader.Config.menuKeyLabel() + " or Esc closes. Chat: /mods";
        } else {
            count.text = "";
            count.visible = prev.visible = next.visible = false;
            hint.text = "Click a mod to switch it on/off. " + edenmod.loader.Config.menuKeyLabel() + " or Esc closes. Chat: /mods";
        }
    }

    @Override
    public void a(float f, SpriteBatch sb, ModelBatch mb, float f3, BitmapFont font) {
        if (panel == null) return;
        sb.begin();
        panel.draw(f, sb, mb, f3, font);
        line.draw(f, sb, mb, f3, font);
        if (count.visible) count.draw(f, sb, mb, f3, font);
        if (prev.visible) prev.draw(f, sb, mb, f3, font);
        if (next.visible) next.draw(f, sb, mb, f3, font);
        for (c b : rows) b.draw(f, sb, mb, f3, font);
        msg.draw(f, sb, mb, f3, font);
        hint.draw(f, sb, mb, f3, font);
        close.draw(f, sb, mb, f3, font);
        sb.end();
    }

    @Override
    public void b() {}

    @Override
    public boolean scrolled(float amountX, float amountY) {
        if (panel == null || total <= VISIBLE) return super.scrolled(amountX, amountY);
        if (amountY != 0f) turn(amountY < 0f ? 1 : -1);          // wheel down opens the next page
        return true;
    }

    @Override
    public boolean keyDown(int keycode) {
        if (panel != null && total > VISIBLE) {
            if (keycode == KEY_LEFT || keycode == KEY_PAGE_UP || keycode == KEY_LBRACKET) { turn(-1); return true; }
            if (keycode == KEY_RIGHT || keycode == KEY_PAGE_DOWN || keycode == KEY_RBRACKET) { turn(1); return true; }
            if (keycode == KEY_HOME) { turn(-page); return true; }
            if (keycode == KEY_END) { turn(pageCount() - 1 - page); return true; }
        }
        return super.keyDown(keycode);
    }

    @Override
    public boolean touchUp(int x, int y, int pointer, int button) {
        if (button == 0 && panel != null) {
            float s = scale();
            if (close.isInside(x, y, s)) { e(); return true; }
            if (prev.visible && prev.isInside(x, y, s)) { turn(-1); return true; }
            if (next.visible && next.isInside(x, y, s)) { turn(1); return true; }
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).isInside(x, y, s)) {
                    message = edenmod.loader.ModControl.toggle(ids.get(i));
                    refresh();
                    return true;
                }
            }
        }
        return net.osaris.alchemist.i.fj.a(x, y, pointer, button) || super.touchUp(x, y, pointer, button);
    }

    @Override
    public boolean mouseMoved(int x, int y) {
        net.osaris.alchemist.i.fj.a(x, y);
        if (panel == null) return false;
        float s = scale();
        close.onHover(x, y, s);
        for (c b : rows) b.onHover(x, y, s);
        if (prev.visible) prev.onHover(x, y, s);
        if (next.visible) next.onHover(x, y, s);
        return super.mouseMoved(x, y);
    }
}
