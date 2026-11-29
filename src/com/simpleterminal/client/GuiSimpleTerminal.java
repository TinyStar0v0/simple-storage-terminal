package com.simpleterminal.client;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemBlock;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import com.simpleterminal.SimpleTerminalMod;
import com.simpleterminal.block.TileEntitySimpleTerminal;
import com.simpleterminal.container.ContainerSimpleTerminal;
import com.simpleterminal.network.MessageExtract;
import com.simpleterminal.network.MessageRequest;
import com.simpleterminal.network.MessageStore;

/** AE2-style storage terminal: search field and scrolling item grid. */
public class GuiSimpleTerminal extends GuiContainer {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        "simpleterminal",
        "textures/gui/terminal.png");

    private static final int GRID_X = 8;
    private static final int GRID_Y = 22;
    private static final int COLS = 9;
    private static final int ROWS = 4;
    private static final int CELL = 18;
    private static final int VISIBLE = COLS * ROWS;

    private static final int SCROLL_X = 172;
    private static final int SCROLL_Y = 22;
    private static final int SCROLL_W = 6;
    private static final int SCROLL_H = 72;

    private static final int SORT_X = 182;
    private static final int SORT_W = 70;
    private static final int SORT_H = 16;
    private static final int SORT_Y = 96;

    public enum SortMode {
        NAME,
        COUNT,
        TYPE
    }

    private static SortMode sortMode = SortMode.NAME;

    private final TileEntitySimpleTerminal tile;
    private final int tx, ty, tz;

    private GuiTextField search;
    private int scrollRow;
    private boolean draggingScroll;
    private int dragOffset;
    private int tickCounter;
    private long lastScrollMs;
    private static Method vanillaDrawItem;

    private final List<ItemStack> visibleStacks = new ArrayList<>();
    private final List<Long> visibleCounts = new ArrayList<>();
    private ClientTerminalCache.Snapshot lastSnapshot;

    public GuiSimpleTerminal(EntityPlayer player, TileEntitySimpleTerminal tile, int x, int y, int z) {
        super(new ContainerSimpleTerminal(player, tile, x, y, z));
        this.tile = tile;
        this.tx = x;
        this.ty = y;
        this.tz = z;
        this.field_146999_f = 256;
        this.field_147000_g = 190;
    }

    @Override
    public void func_73866_w_() {
        super.func_73866_w_();
        this.search = new GuiTextField(this.field_146289_q, this.field_147003_i + 8, this.field_147009_r + 4, 150, 12);
        this.search.func_146203_f(48);
        this.search.func_146185_a(false);
        this.search.func_146193_g(0xFFFFFF);
        this.search.func_146195_b(false);
        SimpleTerminalMod.NETWORK.sendToServer(new MessageRequest(tx, ty, tz));
    }

    // ------------------------------------------------------------------
    // rendering
    // ------------------------------------------------------------------

    @Override
    protected void func_146976_a(float partialTicks, int mouseX, int mouseY) {
        // GUI backgrounds must not inherit the world's lighting; otherwise the
        // light panel is rendered much darker than its texture.
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.field_146297_k.func_110434_K()
            .func_110577_a(TEXTURE);
        func_73729_b(field_147003_i, field_147009_r, 0, 0, field_146999_f, field_147000_g);

        // search box background
        Gui.func_73734_a(field_147003_i + 8, field_147009_r + 4, field_147003_i + 178, field_147009_r + 16, 0xFF3A3A3A);
        Gui.func_73734_a(field_147003_i + 9, field_147009_r + 5, field_147003_i + 177, field_147009_r + 15, 0xFF1E1E1E);

        // vanilla container slot texture (resource packs can override it)
        this.field_146297_k.func_110434_K().func_110577_a(field_147001_a);

        // item grid
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                drawSlot(field_147003_i + GRID_X + col * CELL, field_147009_r + GRID_Y + row * CELL);
            }
        }

        // player inventory

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlot(field_147003_i + 8 + col * CELL, field_147009_r + 104 + row * CELL);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlot(field_147003_i + 8 + col * CELL, field_147009_r + 162);
        }

        // scrollbar
        Gui.func_73734_a(
            field_147003_i + SCROLL_X,
            field_147009_r + SCROLL_Y,
            field_147003_i + SCROLL_X + SCROLL_W,
            field_147009_r + SCROLL_Y + SCROLL_H,
            0xFF1E1E1E);
        int rows = totalRows();
        if (rows > ROWS) {
            int thumbH = Math.max(10, SCROLL_H * ROWS / rows);
            int maxScroll = rows - ROWS;
            int thumbY = SCROLL_Y + (maxScroll == 0 ? 0 : (SCROLL_H - thumbH) * scrollRow / maxScroll);
            Gui.func_73734_a(
                field_147003_i + SCROLL_X + 1,
                field_147009_r + thumbY + 1,
                field_147003_i + SCROLL_X + SCROLL_W - 1,
                field_147009_r + thumbY + thumbH - 1,
                0xFFA0A0A0);
        }
    }

    private void drawSlot(int itemX, int itemY) {
        // Gui.drawRect() leaves its colour set; reset before every textured slot
        // or the vanilla slot texture is tinted almost black.
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        // xDisplayPosition/yDisplayPosition point at the 16x16 item; the vanilla
        // 18x18 slot frame starts one pixel up/left.
        func_73729_b(itemX - 1, itemY - 1, 7, 83, 18, 18);
    }

    @Override
    protected void func_146979_b(int mouseX, int mouseY) {
        int hovered = indexAt(mouseX, mouseY);

        int start = scrollRow * COLS;
        int end = Math.min(visibleStacks.size(), start + VISIBLE);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        RenderHelper.func_74519_b();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        for (int i = start; i < end; i++) {
            ItemStack rendered = visibleStacks.get(i);
            if (rendered == null) continue;
            int slot = i - start;
            int col = slot % COLS;
            int row = slot / COLS;
            int x = GRID_X + col * CELL;
            int y = GRID_Y + row * CELL;
            if (i == hovered) {
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                Gui.func_73734_a(x - 1, y - 1, x + 17, y + 17, 0x66FFFFFF);
                GL11.glDisable(GL11.GL_BLEND);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
            // func_146982_a/RenderItem disables GL_TEXTURE_2D after each item;
            // vanilla re-enables it per slot. Re-enable before every item or only
            // the first icon (and all count text) is textured.
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            drawVanillaItem(rendered, x, y);
        }
        RenderHelper.func_74518_a();

        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        // Counts are drawn after the item models; with depth test on the model
        // could cover the number.
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        for (int i = start; i < end; i++) {
            long count = visibleCounts.get(i);
            if (count <= 0) continue;
            int slot = i - start;
            int col = slot % COLS;
            int row = slot / COLS;
            int x = GRID_X + col * CELL;
            int y = GRID_Y + row * CELL;
            drawSmallCount(formatCount(count), x + 16, y + 9);
        }
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

        if (visibleStacks.isEmpty()) {
            String hint = StatCollector.func_74838_a(
                lastSnapshot == null ? "gui.simpleterminal.loading" : "gui.simpleterminal.empty");
            func_73732_a(field_146289_q, hint, GRID_X + COLS * CELL / 2, GRID_Y + ROWS * CELL / 2 - 4, 0x707070);
        }

        String status = StatCollector.func_74838_a("gui.simpleterminal.status")
            + " "
            + visibleStacks.size()
            + "/"
            + totalEntries();
        func_73731_b(field_146289_q, status, 8, 184, 0x404040);

        func_73731_b(
            field_146289_q,
            StatCollector.func_74838_a("gui.simpleterminal.sort"),
            SORT_X,
            84,
            0x303030);
        SortMode[] modes = SortMode.values();
        for (int i = 0; i < modes.length; i++) {
            int y = SORT_Y + i * (SORT_H + 4);
            boolean active = sortMode == modes[i];
            boolean hover = isInSortButton(mouseX, mouseY, i);
            Gui.func_73734_a(SORT_X, y, SORT_X + SORT_W, y + SORT_H, 0xFF5A5A5A);
            Gui.func_73734_a(
                SORT_X + 1,
                y + 1,
                SORT_X + SORT_W - 1,
                y + SORT_H - 1,
                active ? 0xFF73A873 : (hover ? 0xFFE0E0E0 : 0xFFBEBEBE));
            func_73732_a(
                field_146289_q,
                StatCollector.func_74838_a("gui.simpleterminal.sort." + modes[i].name().toLowerCase(Locale.ROOT)),
                SORT_X + SORT_W / 2,
                y + 4,
                active ? 0xFFFFFF : 0x202020);
        }

        if (this.search != null && !this.search.func_146179_b()
            .isEmpty()) {
            Gui.func_73734_a(160, 4, 178, 16, 0xFF555555);
            Gui.func_73734_a(161, 5, 177, 15, 0xFFC8C8C8);
            func_73732_a(field_146289_q, "x", 169, 6, 0x202020);
        }
    }

    private void drawVanillaItem(ItemStack stack, int x, int y) {
        try {
            if (vanillaDrawItem == null) {
                vanillaDrawItem = GuiContainer.class.getDeclaredMethod(
                    "func_146982_a",
                    ItemStack.class,
                    int.class,
                    int.class,
                    String.class);
                vanillaDrawItem.setAccessible(true);
            }
            vanillaDrawItem.invoke(this, stack, x, y, null);
        } catch (Throwable t) {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            this.field_146296_j.func_77015_a(
                this.field_146289_q,
                this.field_146297_k.func_110434_K(),
                stack,
                x,
                y);
        }
    }
    private void drawSmallCount(String text, int right, int bottom) {
        GL11.glPushMatrix();
        GL11.glScalef(0.5F, 0.5F, 0.5F);
        int w = this.field_146289_q.func_78256_a(text);
        this.field_146289_q.func_78276_b(text, (right + 1) * 2 - w, (bottom + 3) * 2, 0xFFFFFF);
        GL11.glPopMatrix();
    }

    @Override
    public void func_73863_a(int mouseX, int mouseY, float partialTicks) {
        super.func_73863_a(mouseX, mouseY, partialTicks);
        if (this.search == null) return;

        this.search.func_146194_f();
        if (this.search.func_146179_b()
            .isEmpty() && !this.search.func_146206_l()) {
            this.field_146289_q.func_78276_b(
                StatCollector.func_74838_a("gui.simpleterminal.search"),
                this.field_147003_i + 11,
                this.field_147009_r + 7,
                0x707070);
        }

        int hovered = indexAt(mouseX, mouseY);
        if (hovered >= 0 && hovered < visibleStacks.size() && visibleStacks.get(hovered) != null) {
            drawItemTooltip(visibleStacks.get(hovered), visibleCounts.get(hovered), mouseX, mouseY);
        } else if (mouseX >= field_147003_i + SCROLL_X && mouseX < field_147003_i + SCROLL_X + SCROLL_W
            && mouseY >= field_147009_r + SCROLL_Y && mouseY < field_147009_r + SCROLL_Y + SCROLL_H) {
            func_146283_a(
                java.util.Collections.singletonList(StatCollector.func_74838_a("gui.simpleterminal.scroll")),
                mouseX,
                mouseY);
        }
    }

    private void drawItemTooltip(ItemStack stack, long count, int mouseX, int mouseY) {
        if (NEICompat.isAvailable()) return;
        List<String> lines = new ArrayList<>();
        lines.add(stack.func_82833_r());
        lines.add("\u00a77" + formatCount(count) + " \u00a78x");
        try {
            List extra = stack.func_82840_a(this.field_146297_k.field_71439_g, false);
            if (extra != null && extra.size() > 1) {
                lines.addAll(extra.subList(1, extra.size()));
            }
        } catch (Throwable ignored) {}
        func_146283_a(lines, mouseX, mouseY);
    }

    // ------------------------------------------------------------------
    // input
    // ------------------------------------------------------------------

    @Override
    protected void func_73864_a(int mouseX, int mouseY, int button) {
        if (isInSearchClear(mouseX, mouseY)) {
            clearSearch();
            return;
        }
        if (isInSearch(mouseX, mouseY)) {
            if (button == 1) {
                clearSearch();
                return;
            }
            this.search.func_146192_a(mouseX, mouseY, button);
            this.search.func_146195_b(true);
            return;
        }
        this.search.func_146195_b(false);

        if (button == 0 && isInScrollbar(mouseX, mouseY)) {
            this.draggingScroll = true;
            this.dragOffset = 0;
            scrollToMouse(mouseY);
            return;
        }

        SortMode[] modes = SortMode.values();
        for (int i = 0; i < modes.length; i++) {
            if (isInSortButton(mouseX, mouseY, i)) {
                sortMode = modes[i];
                setScrollRow(0);
                updateFilter();
                return;
            }
        }

        if (isInGrid(mouseX, mouseY)) {
            int index = indexAt(mouseX, mouseY);
            if (index >= 0 && index < visibleStacks.size() && visibleStacks.get(index) != null) {
                ItemStack stack = visibleStacks.get(index);
                boolean shift = func_146272_n();
                // Vanilla-like: left = full stack, right = one item.
                int amount = button == 1 ? 1 : stack.func_77976_d();
                SimpleTerminalMod.NETWORK.sendToServer(new MessageExtract(tx, ty, tz, stack, amount, shift));
                return;
            }
            if (button == 0) {
                ItemStack cursor = this.field_146297_k.field_71439_g.field_71071_by.func_70445_o();
                if (cursor != null) {
                    int amount = button == 1 ? 1 : cursor.field_77994_a;
                    SimpleTerminalMod.NETWORK.sendToServer(new MessageStore(tx, ty, tz, cursor, amount));
                    return;
                }
            }
            return;
        }

        super.func_73864_a(mouseX, mouseY, button);
    }

    @Override
    protected void func_146286_b(int mouseX, int mouseY, int button) {
        this.draggingScroll = false;
        super.func_146286_b(mouseX, mouseY, button);
    }

    @Override
    protected void func_146273_a(int mouseX, int mouseY, int clickedButton, long timeSinceLastClick) {
        if (this.draggingScroll) {
            scrollToMouse(mouseY);
            return;
        }
        super.func_146273_a(mouseX, mouseY, clickedButton, timeSinceLastClick);
    }

    @Override
    public void func_146274_d() {
        // This also dispatches mouse button events; skipping super() breaks all
        // left/right clicks in the GUI. Wheel scrolling is additionally handled
        // by Forge MouseEvent in ClientProxy.
        super.func_146274_d();
    }

    public void scrollBy(int wheel) {
        if (wheel == 0) return;
        long now = System.currentTimeMillis();
        if (now - lastScrollMs < 25L) return;
        lastScrollMs = now;
        int lines = wheel / 120;
        if (lines == 0) lines = wheel > 0 ? 1 : -1;
        setScrollRow(scrollRow - lines);
    }

    @Override
    protected void func_73869_a(char typedChar, int keyCode) {
        if (this.search.func_146206_l()) {
            if (keyCode == 1) {
                if (!this.search.func_146179_b()
                    .isEmpty()) {
                    clearSearch();
                    return;
                }
                this.search.func_146195_b(false);
                return;
            }
            if (keyCode == 28) {
                this.search.func_146195_b(false);
                return;
            }
            if (keyCode == 14 && func_146271_m()) {
                clearSearch();
                return;
            }
            if (this.search.func_146201_a(typedChar, keyCode)) {
                setScrollRow(0);
                updateFilter();
                return;
            }
            return;
        }
        if (keyCode == 33) { // F
            this.search.func_146195_b(true);
            return;
        }
        if (keyCode == 1) {
            this.field_146297_k.func_147108_a(null);
            return;
        }
        super.func_73869_a(typedChar, keyCode);
    }

    @Override
    public void func_73876_c() {
        super.func_73876_c();
        tickCounter++;
        if (tickCounter % 40 == 0) {
            SimpleTerminalMod.NETWORK.sendToServer(new MessageRequest(tx, ty, tz));
        }
        ClientTerminalCache.Snapshot snapshot = ClientTerminalCache.get(tx, ty, tz);
        if (snapshot != lastSnapshot) {
            lastSnapshot = snapshot;
            updateFilter();
        }
    }

    // ------------------------------------------------------------------
    // data / helpers
    // ------------------------------------------------------------------

    private void updateFilter() {
        visibleStacks.clear();
        visibleCounts.clear();
        if (lastSnapshot == null) return;

        String query = this.search == null ? ""
            : this.search.func_146179_b()
                .trim()
                .toLowerCase(Locale.ROOT);

        final List<ItemStack> stacks = new ArrayList<>();
        final List<Long> counts = new ArrayList<>();
        for (int i = 0; i < lastSnapshot.stacks.length; i++) {
            ItemStack stack = lastSnapshot.stacks[i];
            if (stack == null) continue;
            if (!query.isEmpty()) {
                String name = stack.func_82833_r();
                if (name == null || !PinyinSearch.matches(name, query)) continue;
            }
            stacks.add(stack);
            counts.add(lastSnapshot.counts[i]);
        }

        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < stacks.size(); i++) order.add(i);
        final SortMode mode = sortMode;
        Collections.sort(order, new Comparator<Integer>() {

            @Override
            public int compare(Integer a, Integer b) {
                ItemStack sa = stacks.get(a);
                ItemStack sb = stacks.get(b);
                int cmp;
                if (mode == SortMode.COUNT) {
                    cmp = Long.compare(counts.get(b), counts.get(a));
                } else if (mode == SortMode.TYPE) {
                    cmp = String.CASE_INSENSITIVE_ORDER.compare(
                        sa.func_77973_b()
                            .func_77658_a(),
                        sb.func_77973_b()
                            .func_77658_a());
                } else {
                    cmp = String.CASE_INSENSITIVE_ORDER.compare(sa.func_82833_r(), sb.func_82833_r());
                }
                if (cmp != 0) return cmp;
                return String.CASE_INSENSITIVE_ORDER.compare(sa.func_82833_r(), sb.func_82833_r());
            }
        });

        for (Integer index : order) {
            visibleStacks.add(stacks.get(index));
            visibleCounts.add(counts.get(index));
        }
        setScrollRow(scrollRow);
    }

    private int totalEntries() {
        return lastSnapshot == null ? 0 : lastSnapshot.stacks.length;
    }

    private int totalRows() {
        return (visibleStacks.size() + COLS - 1) / COLS;
    }

    private int maxScrollRow() {
        return Math.max(0, totalRows() - ROWS);
    }

    private void setScrollRow(int row) {
        this.scrollRow = Math.max(0, Math.min(maxScrollRow(), row));
    }

    private void scrollToMouse(int mouseY) {
        int rows = totalRows();
        if (rows <= ROWS) return;
        int thumbH = Math.max(10, SCROLL_H * ROWS / rows);
        int rel = mouseY - (field_147009_r + SCROLL_Y) - thumbH / 2;
        int span = SCROLL_H - thumbH;
        if (span <= 0) return;
        int maxScroll = rows - ROWS;
        setScrollRow((int) Math.round((double) rel * maxScroll / span));
    }

    private boolean isInSearch(int mouseX, int mouseY) {
        return mouseX >= field_147003_i + 8 && mouseX < field_147003_i + 158 && mouseY >= field_147009_r + 4
            && mouseY < field_147009_r + 16;
    }

    private boolean isInSearchClear(int mouseX, int mouseY) {
        return mouseX >= field_147003_i + 160 && mouseX < field_147003_i + 178
            && mouseY >= field_147009_r + 4
            && mouseY < field_147009_r + 16;
    }

    private void clearSearch() {
        this.search.func_146180_a("");
        setScrollRow(0);
        updateFilter();
    }

    private boolean isInGrid(int mouseX, int mouseY) {
        return mouseX >= field_147003_i + GRID_X - 1 && mouseX < field_147003_i + GRID_X - 1 + COLS * CELL
            && mouseY >= field_147009_r + GRID_Y - 1
            && mouseY < field_147009_r + GRID_Y - 1 + ROWS * CELL;
    }

    private boolean isInScrollbar(int mouseX, int mouseY) {
        return mouseX >= field_147003_i + SCROLL_X && mouseX < field_147003_i + SCROLL_X + SCROLL_W
            && mouseY >= field_147009_r + SCROLL_Y && mouseY < field_147009_r + SCROLL_Y + SCROLL_H;
    }

    private boolean isInSortButton(int mouseX, int mouseY, int index) {
        int y = field_147009_r + SORT_Y + index * (SORT_H + 4);
        return mouseX >= field_147003_i + SORT_X && mouseX < field_147003_i + SORT_X + SORT_W
            && mouseY >= y
            && mouseY < y + SORT_H;
    }

    public int getTileX() {
        return tx;
    }

    public int getTileY() {
        return ty;
    }

    public int getTileZ() {
        return tz;
    }

    public ClientTerminalCache.Snapshot getSnapshot() {
        return lastSnapshot;
    }

    public boolean hasAny(ItemStack[] options) {
        if (options == null) return false;
        for (ItemStack option : options) {
            if (option == null) continue;
            com.simpleterminal.storage.ItemKey key = new com.simpleterminal.storage.ItemKey(option);
            if (lastSnapshot != null) {
                for (ItemStack stored : lastSnapshot.stacks) {
                    if (stored != null && key.matches(stored)) return true;
                }
            }
            if (field_146297_k.field_71439_g != null) {
                for (int i = 0; i < 36; i++) {
                    ItemStack inv = field_146297_k.field_71439_g.field_71071_by.func_70301_a(i);
                    if (inv != null && key.matches(inv)) return true;
                }
            }
        }
        return false;
    }

    /**
     * Pick one ore-dictionary/recipe alternative that actually exists in the
     * terminal's current storage snapshot. Falls back to the first option.
     */
    public ItemStack pickAvailable(ItemStack[] options) {
        if (options == null || options.length == 0) return null;
        if (lastSnapshot != null) {
            for (ItemStack option : options) {
                if (option == null) continue;
                com.simpleterminal.storage.ItemKey key = new com.simpleterminal.storage.ItemKey(option);
                for (ItemStack stored : lastSnapshot.stacks) {
                    if (stored != null && key.matches(stored)) {
                        ItemStack copy = option.func_77946_l();
                        copy.field_77994_a = Math.max(1, Math.min(copy.field_77994_a, 64));
                        return copy;
                    }
                }
            }
        }
        if (field_146297_k.field_71439_g != null) {
            for (ItemStack option : options) {
                if (option == null) continue;
                com.simpleterminal.storage.ItemKey key = new com.simpleterminal.storage.ItemKey(option);
                for (int i = 0; i < 36; i++) {
                    ItemStack inv = field_146297_k.field_71439_g.field_71071_by.func_70301_a(i);
                    if (inv != null && key.matches(inv)) {
                        ItemStack copy = option.func_77946_l();
                        copy.field_77994_a = Math.max(1, Math.min(copy.field_77994_a, 64));
                        return copy;
                    }
                }
            }
        }
        return options[0] == null ? null : options[0].func_77946_l();
    }

    /** Used by the optional NEI object handler so R/U work on the item grid. */
    public ItemStack getHoveredStack(int mouseX, int mouseY) {
        int index = indexAt(mouseX, mouseY);
        if (index < 0 || index >= visibleStacks.size()) return null;
        ItemStack stack = visibleStacks.get(index)
            .func_77946_l();
        // NEI shows the stack size in its tooltip; the grid itself draws the exact
        // count separately.
        stack.field_77994_a = (int) Math.min(visibleCounts.get(index), 64L);
        return stack;
    }

    private int indexAt(int mouseX, int mouseY) {
        if (!isInGrid(mouseX, mouseY)) return -1;
        int col = (mouseX - field_147003_i - GRID_X + 1) / CELL;
        int row = (mouseY - field_147009_r - GRID_Y + 1) / CELL;
        int index = (scrollRow + row) * COLS + col;
        return index >= 0 && index < visibleStacks.size() ? index : -1;
    }

    private static String formatCount(long count) {
        if (count < 1000L) return Long.toString(count);
        if (count < 1000000L) return trim(count / 1000.0D) + "k";
        if (count < 1000000000L) return trim(count / 1000000.0D) + "M";
        return trim(count / 1000000000.0D) + "B";
    }

    private static String trim(double value) {
        String text = String.format(Locale.ROOT, "%.1f", value);
        if (text.endsWith(".0")) text = text.substring(0, text.length() - 2);
        return text;
    }

}










