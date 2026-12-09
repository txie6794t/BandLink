package tw.bandlink;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

import tw.bandlink.features.SettingsFeature;
import tw.bandlink.proto.xiaomi.XiaomiSystem;
import tw.bandlink.ui.DragSort;
import tw.bandlink.ui.Rows;
import tw.bandlink.ui.ToggleView;
import tw.bandlink.ui.Ui;

/**
 * The band's own home: the app menu (order and which apps show) and the widget pages you swipe
 * to from the watchface. Edits stay local until "套用到手環". Base of the App 管理 page, which adds
 * these two cards next to the third-party apps.
 */
public abstract class BandMenuActivity extends BaseActivity {
    private static final class MenuItem {
        final String code;
        final String name;
        final boolean settings;
        boolean enabled;

        MenuItem(final XiaomiSystem.DisplayItem d) {
            code = d.getCode();
            name = d.getName();
            settings = d.getIsSettings() == 1;
            enabled = !d.getDisabled();
        }
    }

    private LinearLayout menuBody;
    private TextView menuSub;
    private LinearLayout widgetBody;
    private TextView widgetSub;

    private XiaomiSystem.DisplayItems menuSource;
    private final List<MenuItem> menu = new ArrayList<>();
    private boolean menuDirty = false;

    private XiaomiSystem.WidgetScreens widgetSource;
    private final List<XiaomiSystem.WidgetScreen> screens = new ArrayList<>();
    private boolean widgetsDirty = false;

    /** The band's built-in app menu (on/off and order). */
    protected void addMenuCard(final LinearLayout col) {
        final LinearLayout menuCard = Ui.card(this);
        menuCard.addView(Ui.title(this, "手環選單（內建 App）"));
        menuSub = Ui.subtitle(this, "");
        menuCard.addView(menuSub);
        menuBody = new LinearLayout(this);
        menuBody.setOrientation(LinearLayout.VERTICAL);
        menuBody.setPadding(0, Ui.dp(this, 8), 0, 0);
        menuCard.addView(menuBody);
        menuCard.addView(buttons(v -> applyMenu(), v -> {
            menuSource = null;
            menuDirty = false;
            onBandChanged();
        }));
        col.addView(menuCard, Ui.stacked(this));
    }

    /** Widget pages swiped to from the watchface. */
    protected void addWidgetCard(final LinearLayout col) {
        final LinearLayout widgetCard = Ui.card(this);
        widgetCard.addView(Ui.title(this, "小工具頁"));
        widgetSub = Ui.subtitle(this, "");
        widgetCard.addView(widgetSub);
        widgetBody = new LinearLayout(this);
        widgetBody.setOrientation(LinearLayout.VERTICAL);
        widgetBody.setPadding(0, Ui.dp(this, 8), 0, 0);
        widgetCard.addView(widgetBody);
        final TextView add = Ui.pillButton(this, "＋ 新增一頁", false, v -> editScreen(-1));
        final LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aLp.setMargins(0, Ui.dp(this, 12), 0, 0);
        widgetCard.addView(add, aLp);
        widgetCard.addView(buttons(v -> applyWidgets(), v -> {
            widgetSource = null;
            widgetsDirty = false;
            onBandChanged();
        }));
        col.addView(widgetCard, Ui.stacked(this));
    }

    private LinearLayout buttons(final View.OnClickListener apply, final View.OnClickListener revert) {
        final LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.HORIZONTAL);
        b.setPadding(0, Ui.dp(this, 16), 0, 0);
        b.addView(Ui.pillButton(this, "還原", false, revert));
        b.addView(new View(this), new LinearLayout.LayoutParams(Ui.dp(this, 10), 1));
        b.addView(Ui.pillButton(this, "套用到手環", true, apply));
        return b;
    }

    // ------------------------------------------------------------------ render

    @Override
    public void onBandChanged() {
        if (menuBody == null) {
            return;
        }
        final SettingsFeature s = app.settings();
        if (s.displayItems() != null && s.displayItems() != menuSource && !menuDirty) {
            menuSource = s.displayItems();
            menu.clear();
            for (final XiaomiSystem.DisplayItem d : menuSource.getDisplayItemList()) {
                menu.add(new MenuItem(d));
            }
            renderMenu();
        } else if (s.displayItems() == null) {
            menuSub.setVisibility(View.VISIBLE);
            menuSub.setText(band.isConnected() ? "讀取中…" : "手環沒有連線");
        }
        if (widgetBody == null) {
            return;
        }
        if (s.widgetScreens() != null && s.widgetScreens() != widgetSource && !widgetsDirty) {
            widgetSource = s.widgetScreens();
            screens.clear();
            screens.addAll(widgetSource.getWidgetScreenList());
            renderWidgets();
        } else if (s.widgetScreens() == null) {
            widgetSub.setText(band.isConnected() ? "讀取中…" : "手環沒有連線");
        }
    }

    private void renderMenu() {
        menuSub.setText(menuDirty ? "已修改，還沒套用" : "");
        menuSub.setVisibility(menuDirty ? View.VISIBLE : View.GONE);
        menuBody.removeAllViews();
        // enabled first in their order, then disabled
        for (int i = 0; i < menu.size(); i++) {
            final MenuItem m = menu.get(i);
            final LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.HORIZONTAL);
            right.setGravity(Gravity.CENTER_VERTICAL);
            final ToggleView t = new ToggleView(this);
            t.setChecked(m.enabled);
            t.setEnabled(!m.settings);
            t.setOnChange(checked -> {
                m.enabled = checked;
                menuDirty = true;
                renderMenu();
            });
            right.addView(t);
            final TextView handle = handle();
            right.addView(handle);
            final LinearLayout row = Rows.row(this, m.name, null, right);
            row.setPadding(Ui.dp(this, 6), row.getPaddingTop(), 0, row.getPaddingBottom());
            if (!m.enabled) {
                row.getChildAt(0).setAlpha(0.45f);
            }
            menuBody.addView(row);
            DragSort.attach(menuBody, row, handle, (from, to) -> moveMenu(from, to - from));
        }
    }

    /** The ≡ grip that drags a row. */
    private TextView handle() {
        final TextView h = Ui.text(this, "≡", 22, Ui.TEXT_DIM);
        h.setGravity(Gravity.CENTER);
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44));
        lp.setMargins(Ui.dp(this, 4), 0, 0, 0);
        h.setLayoutParams(lp);
        return h;
    }

    private void moveMenu(final int i, final int d) {
        final MenuItem m = menu.remove(i);
        menu.add(i + d, m);
        menuDirty = true;
        renderMenu();
    }

    private void applyMenu() {
        if (!band.isConnected() || menuSource == null) {
            toast("手環沒有連線");
            return;
        }
        final List<String> codes = new ArrayList<>();
        final List<Boolean> on = new ArrayList<>();
        for (final MenuItem m : menu) {
            codes.add(m.code);
            on.add(m.enabled);
        }
        app.settings().setDisplayItems(codes, on);
        menuDirty = false;
        menuSource = null; // take the band's answer when it comes
        toast("已送出主選單");
    }

    // ------------------------------------------------------------------ widgets

    private String partTitle(final XiaomiSystem.WidgetPart p) {
        if (p.hasTitle() && !p.getTitle().isEmpty()) {
            return p.getTitle();
        }
        final XiaomiSystem.WidgetParts all = app.settings().widgetParts();
        if (all != null) {
            for (final XiaomiSystem.WidgetPart k : all.getWidgetPartList()) {
                if (k.getType() == p.getType() && k.getId() == p.getId() && !k.getTitle().isEmpty()) {
                    return k.getTitle();
                }
            }
        }
        return "小工具 " + p.getId();
    }

    private static String layoutName(final int layout) {
        switch (layout) {
            case SettingsFeature.LAYOUT_TWO_SMALL: return "上下兩格";
            case SettingsFeature.LAYOUT_ONE_TALL: return "整頁一格";
            default: return "版面 " + layout;
        }
    }

    private void renderWidgets() {
        final XiaomiSystem.WidgetsCapabilities cap = widgetSource != null ? widgetSource.getWidgetsCapabilities() : null;
        final String range = cap != null && cap.getMaxWidgets() > 0
                ? "（" + Math.max(1, cap.getMinWidgets()) + "–" + cap.getMaxWidgets() + " 頁）" : "";
        widgetSub.setText((widgetsDirty ? "已修改，還沒套用。" : "") + "在錶盤上滑動看到的小工具頁" + range
                + "。點一頁可以換內容，按住 ≡ 拖動調順序。");
        widgetBody.removeAllViews();
        for (int i = 0; i < screens.size(); i++) {
            final XiaomiSystem.WidgetScreen sc = screens.get(i);
            final int index = i;
            final StringBuilder parts = new StringBuilder();
            for (final XiaomiSystem.WidgetPart p : sc.getWidgetPartList()) {
                if (parts.length() > 0) {
                    parts.append("・");
                }
                parts.append(partTitle(p));
            }
            final LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.HORIZONTAL);
            right.setGravity(Gravity.CENTER_VERTICAL);
            right.addView(Rows.mini(this, "✕", v -> removeScreen(index)));
            final TextView handle = handle();
            right.addView(handle);
            final LinearLayout row = Rows.row(this, "第 " + (i + 1) + " 頁・" + layoutName(sc.getLayout()),
                    parts.length() == 0 ? "（空）" : parts.toString(), right);
            row.setPadding(Ui.dp(this, 6), row.getPaddingTop(), 0, row.getPaddingBottom());
            Ui.pressable(row, v -> editScreen(index));
            widgetBody.addView(row);
            DragSort.attach(widgetBody, row, handle, (from, to) -> moveScreen(from, to - from));
        }
    }

    private void moveScreen(final int i, final int d) {
        final XiaomiSystem.WidgetScreen s = screens.remove(i);
        screens.add(i + d, s);
        widgetsDirty = true;
        renderWidgets();
    }

    private void removeScreen(final int i) {
        final XiaomiSystem.WidgetsCapabilities cap = widgetSource.getWidgetsCapabilities();
        if (screens.size() <= Math.max(1, cap.getMinWidgets())) {
            toast("至少要留 " + Math.max(1, cap.getMinWidgets()) + " 頁");
            return;
        }
        screens.remove(i);
        widgetsDirty = true;
        renderWidgets();
    }

    /** Pick a layout, then a part for each slot. index -1 adds a new page. */
    private void editScreen(final int index) {
        if (widgetSource == null || app.settings().widgetParts() == null) {
            toast(band.isConnected() ? "還在讀取手環的小工具" : "手環沒有連線");
            return;
        }
        final XiaomiSystem.WidgetsCapabilities cap = widgetSource.getWidgetsCapabilities();
        if (index < 0 && cap.getMaxWidgets() > 0 && screens.size() >= cap.getMaxWidgets()) {
            toast("手環最多 " + cap.getMaxWidgets() + " 頁");
            return;
        }
        final List<Integer> layouts = new ArrayList<>();
        final int supported = cap.getSupportedLayoutStyles();
        for (final int l : new int[]{SettingsFeature.LAYOUT_TWO_SMALL, SettingsFeature.LAYOUT_ONE_TALL}) {
            if (supported == 0 || (supported & l) != 0) {
                layouts.add(l);
            }
        }
        if (layouts.isEmpty()) {
            toast("這支手環的版面 BandLink 還不認得");
            return;
        }
        final String[] labels = new String[layouts.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = layoutName(layouts.get(i));
        }
        Rows.dialog(this).setTitle("選版面")
                .setItems(labels, (d, which) -> {
                    final int layout = layouts.get(which);
                    final int[] slots = layout == SettingsFeature.LAYOUT_ONE_TALL
                            ? new int[]{SettingsFeature.PART_TALL}
                            : new int[]{SettingsFeature.PART_SMALL, SettingsFeature.PART_SMALL};
                    pickParts(index, layout, slots, 0, new ArrayList<>());
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void pickParts(final int index, final int layout, final int[] slots, final int slot,
                           final List<XiaomiSystem.WidgetPart> chosen) {
        if (slot == slots.length) {
            final XiaomiSystem.WidgetScreen.Builder b = index >= 0
                    ? screens.get(index).toBuilder() : XiaomiSystem.WidgetScreen.newBuilder().setId(screens.size() + 1);
            b.setLayout(layout).clearWidgetPart();
            for (final XiaomiSystem.WidgetPart p : chosen) {
                b.addWidgetPart(p);
            }
            if (index >= 0) {
                screens.set(index, b.build());
            } else {
                screens.add(b.build());
            }
            widgetsDirty = true;
            renderWidgets();
            return;
        }
        final List<XiaomiSystem.WidgetPart> options = app.settings().partsOfType(slots[slot]);
        if (options.isEmpty()) {
            toast("手環沒有這個大小的小工具");
            return;
        }
        final String[] names = new String[options.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = partTitle(options.get(i));
        }
        final String where = slots.length == 1 ? "這一格" : (slot == 0 ? "上面那格" : "下面那格");
        Rows.dialog(this).setTitle("選" + where + "的小工具")
                .setItems(names, (d, which) -> {
                    chosen.add(options.get(which));
                    pickParts(index, layout, slots, slot + 1, chosen);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void applyWidgets() {
        if (!band.isConnected() || widgetSource == null) {
            toast("手環沒有連線");
            return;
        }
        app.settings().setWidgetScreens(screens);
        widgetsDirty = false;
        widgetSource = null;
        toast("已送出小工具頁");
    }

    private void toast(final String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
