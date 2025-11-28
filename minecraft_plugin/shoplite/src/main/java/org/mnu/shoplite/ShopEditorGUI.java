package org.mnu.shoplite;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

public class ShopEditorGUI implements Listener {

    private final ShopLitePlugin plugin;
    private ShopConfig config;
    private final PricingEngine pricing; // nullable

    public ShopEditorGUI(ShopLitePlugin plugin, ShopConfig config, PricingEngine pricing) {
        this.plugin = plugin; this.config = config; this.pricing = pricing;
    }
    public ShopEditorGUI(ShopLitePlugin plugin, ShopConfig config){ this(plugin, config, null); }

    // ===== 레이아웃(0-기반) =====
    private static final List<Integer> ITEM_SLOTS = Arrays.asList(
            1,2,3,4,5,6,7,
            19,20,21,22,23,24,25,
            37,38,39,40,41,42,43
    );
    private static final int REG_SAVE_BACK = 0;
    private static final int PREV_SLOT     = 45;
    private static final int NEXT_SLOT     = 53;

    // 가격 설정 화면
    private static final int PRICE_SAVE_EXIT = 0;
    private static final int ITEM_INPUT      = 13; // 빈칸. 커서 아이템을 '고스트'로 표시
    private static final int BUY_LABEL       = 22;
    private static final int SELL_LABEL      = 40;
    private static final int TOGGLE_BULK_BUY = 31;
    private static final int TOGGLE_BULK_SELL= 49;
    private static final int DELETE_SLOT     = 53;

    private static final int[] STEPS = {1,10,100,1000,10000,100000};
    private static final int[] BUY_DEC = {19,20,21,28,29,30};
    private static final int[] BUY_INC = {23,24,25,32,33,34};
    private static final int[] SELL_DEC= {37,38,39,46,47,48};
    private static final int[] SELL_INC= {41,42,43,50,51,52};

    public void openModify(Player p, String shopKey){ openRegister(p, shopKey, 0); }
    public void openRegister(Player p, String shopKey){ openRegister(p, shopKey, 0); }

    void openRegister(Player p, String shopKey, int page) {
        this.config = plugin.getShopConfig();
        ShopConfig.Shop shop = config.getShop(shopKey);
        if (shop == null) { p.sendMessage(ChatColor.RED+"상점 없음: "+shopKey); return; }

        EditHolder holder = new EditHolder(shopKey, page);
        String title = ChatColor.YELLOW + "물건 등록: " + ChatColor.stripColor(shop.title);
        Inventory inv = Bukkit.createInventory(holder, 54, title);

        fill(inv, blackPane());

        inv.setItem(REG_SAVE_BACK, redPane("저장하고 돌아가기"));

        for (int s : ITEM_SLOTS) inv.setItem(s, null);

        Set<Integer> used = new HashSet<>();
        for (ShopConfig.ShopItem si : shop.items) {
            int ip = Math.max(0, si.page);
            if (ip != page) continue;
            if (si.slot >= 0 && ITEM_SLOTS.contains(si.slot)) {
                inv.setItem(si.slot, previewFor(shopKey, si));
                holder.slotMap.put(si.slot, si);
                used.add(si.slot);
            }
        }
        for (ShopConfig.ShopItem si : shop.items) {
            int ip = Math.max(0, si.page);
            if (ip != page) continue;
            if (si.slot < 0) {
                for (int s : ITEM_SLOTS) {
                    if (!used.contains(s) && inv.getItem(s) == null) {
                        inv.setItem(s, previewFor(shopKey, si));
                        holder.slotMap.put(s, si);
                        used.add(s);
                        break;
                    }
                }
            }
        }

        int maxPage = 0; for (ShopConfig.ShopItem si : shop.items) maxPage = Math.max(maxPage, Math.max(0, si.page));
        int existingTotal = Math.max(1, maxPage+1);

        Set<Integer> occupied = new HashSet<>();
        for (ShopConfig.ShopItem si : shop.items) {
            if (Math.max(0, si.page)!=page) continue;
            if (si.slot>=0) occupied.add(si.slot);
        }
        boolean isFull = occupied.size() >= ITEM_SLOTS.size();
        boolean canNext = (page < existingTotal-1) || isFull;

        inv.setItem(PREV_SLOT, spectral("이전"));
        inv.setItem(NEXT_SLOT, spectral("다음" + (canNext? "" : ChatColor.DARK_GRAY+" (불가)")));

        p.openInventory(inv);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player)) return;
        Player p = (Player)e.getWhoClicked();
        Inventory top = e.getView().getTopInventory(); if (top==null) return;

        int raw = e.getRawSlot();
        int topSize = top.getSize();

        // 하단 인벤토리 허용(가격창에서 시프트클릭만 차단)
        if (raw >= topSize) {
            if (top.getHolder() instanceof PriceHolder && e.isShiftClick()) e.setCancelled(true);
            return;
        }

        if (top.getHolder() instanceof EditHolder) {
            EditHolder holder = (EditHolder) top.getHolder();
            e.setCancelled(true);

            if (raw == REG_SAVE_BACK) {
                p.closeInventory();
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.1f);
                return;
            }

            if (raw == PREV_SLOT || raw == NEXT_SLOT) {
                ShopConfig.Shop shop = config.getShop(holder.shopKey);
                if (shop == null) return;

                int maxPage = 0; for (ShopConfig.ShopItem si : shop.items) maxPage = Math.max(maxPage, Math.max(0, si.page));
                int existingTotal = Math.max(1, maxPage+1);

                java.util.Set<Integer> occupied = new java.util.HashSet<>();
                for (ShopConfig.ShopItem si : shop.items) {
                    if (Math.max(0, si.page)!=holder.page) continue;
                    if (si.slot>=0) occupied.add(si.slot);
                }
                boolean isFull = occupied.size() >= ITEM_SLOTS.size();

                if (raw == PREV_SLOT) {
                    int prev = Math.max(0, holder.page-1);
                    if (prev == holder.page) { p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f); return; }
                    openRegister(p, holder.shopKey, prev);
                } else {
                    boolean canNext = (holder.page < existingTotal-1) || isFull;
                    if (!canNext) { p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f); return; }
                    openRegister(p, holder.shopKey, holder.page+1);
                }
                return;
            }

            if (!ITEM_SLOTS.contains(raw)) return;
            ShopConfig.ShopItem ref = holder.slotMap.get(raw); // null이면 신규
            openPriceEditor(p, holder.shopKey, ref, raw, holder.page);
            return;
        }

        if (top.getHolder() instanceof PriceHolder) {
            PriceHolder h = (PriceHolder) top.getHolder();
            e.setCancelled(true); // 상단은 서버 제어

            // 저장하고 나가기
            if (raw == PRICE_SAVE_EXIT) { saveAndExit(p, top, h); return; }

            // 13번: 빈칸. 커서 아이템을 '고스트'로 복사해서 보여주고, 메타를 그대로 저장 예정
            if (raw == ITEM_INPUT) {
                ItemStack cursor = e.getCursor();
                ItemStack current = top.getItem(ITEM_INPUT);

                // 커서에 아이템 있으면 → 템플릿으로 채택
                if (cursor != null && cursor.getType() != Material.AIR) {
                    ItemStack tpl = cursor.clone();
                    tpl.setAmount(1);
                    h.template = tpl;
                    h.material = tpl.getType(); // fallback용
                    top.setItem(ITEM_INPUT, tpl.clone());
                    refreshPriceWidgets(top, h);
                    clickFx(p);
                    return;
                }

                // 커서가 비고 13번에 뭔가 보이면 → 초기화
                if (current != null && current.getType() != Material.AIR) {
                    top.setItem(ITEM_INPUT, null);
                    h.template = null;
                    h.material = null;
                    refreshPriceWidgets(top, h);
                    clickFx(p);
                    return;
                }

                return;
            }

            int slot = raw;

            int idx = indexOf(BUY_DEC, slot);
            if (idx>=0){int s=STEPS[idx]; h.buy=Math.max(1,h.buy -s); if(h.sell>h.buy)h.sell=h.buy; refreshPriceWidgets(top,h); clickFx(p); return;}
            idx = indexOf(BUY_INC, slot);
            if (idx>=0){int s=STEPS[idx]; h.buy=Math.max(1,h.buy +s); if(h.sell>h.buy)h.sell=h.buy; refreshPriceWidgets(top,h); clickFx(p); return;}
            idx = indexOf(SELL_DEC, slot);
            if (idx>=0){int s=STEPS[idx]; h.sell=Math.max(1,Math.min(h.sell -s, h.buy)); refreshPriceWidgets(top,h); clickFx(p); return;}
            idx = indexOf(SELL_INC, slot);
            if (idx>=0){int s=STEPS[idx]; h.sell=Math.max(1,Math.min(h.sell +s, h.buy)); refreshPriceWidgets(top,h); clickFx(p); return;}

            if (slot == TOGGLE_BULK_BUY) { h.allowBulkBuy = !h.allowBulkBuy; refreshPriceWidgets(top,h); clickFx(p); return; }
            if (slot == TOGGLE_BULK_SELL){ h.allowBulkSell= !h.allowBulkSell; refreshPriceWidgets(top,h); clickFx(p); return; }

            if (slot == DELETE_SLOT) {
                // slot+page 기준으로 삭제
                removeItemEntryBySlotPage(h.shopKey, h.targetSlot, h.returnPage);
                plugin.saveConfig(); plugin.reloadShops();
                this.config = plugin.getShopConfig();
                p.sendMessage(ChatColor.RED + "아이템 삭제 완료");
                p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 0.9f);
                Bukkit.getScheduler().runTask(plugin, () -> openRegister(p, h.shopKey, Math.max(0, h.returnPage)));
                return;
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (top == null) return;
        int topSize = top.getSize();

        // 상단 드래그는 막음
        if (top.getHolder() instanceof EditHolder || top.getHolder() instanceof PriceHolder) {
            for (int rs : e.getRawSlots()) {
                if (rs < topSize) { e.setCancelled(true); return; }
            }
        }
    }

    @EventHandler public void onClose(InventoryCloseEvent e){ }

    private void openPriceEditor(Player p, String shopKey, ShopConfig.ShopItem ref, int targetSlot, int returnPage) {
        ShopConfig.Shop shop = config.getShop(shopKey);
        String title = ChatColor.GOLD + "가격 설정";
        PriceHolder holder = new PriceHolder(shopKey, ref, targetSlot, returnPage);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        fill(inv, blackPane());

        // 기존 등록 아이템의 템플릿이 있으면 불러오기
        ItemStack existed = loadTemplateFromConfig(shopKey, targetSlot, returnPage);
        if (existed != null) {
            holder.template = existed.clone();
            holder.material = existed.getType();
        } else if (ref != null) {
            holder.material = ref.material;
        }

        // 버튼/라벨 배치
        inv.setItem(PRICE_SAVE_EXIT, redPane("저장하고 나가기"));
        inv.setItem(TOGGLE_BULK_BUY,  barrel(ChatColor.GREEN+"대량 구매 "+(holder.allowBulkBuy?"ON":"OFF")));
        inv.setItem(TOGGLE_BULK_SELL, barrel(ChatColor.GREEN+"대량 판매 "+(holder.allowBulkSell?"ON":"OFF")));
        inv.setItem(BUY_LABEL,  emeraldLabel(ChatColor.YELLOW+"구매가: "+holder.buy));
        inv.setItem(SELL_LABEL, emeraldLabel(ChatColor.YELLOW+"판매가: "+holder.sell));
        placeStepButtons(inv, BUY_DEC,  true);
        placeStepButtons(inv, BUY_INC,  false);
        placeStepButtons(inv, SELL_DEC, true);
        placeStepButtons(inv, SELL_INC, false);
        inv.setItem(DELETE_SLOT, barrier("이 아이템 삭제"));

        // 13번: 템플릿이 있으면 보여주고, 없으면 빈칸
        if (holder.template != null) inv.setItem(ITEM_INPUT, holder.template.clone());
        else inv.setItem(ITEM_INPUT, null);

        p.openInventory(inv);
    }

    private void refreshPriceWidgets(Inventory inv, PriceHolder h) {
        inv.setItem(BUY_LABEL,  emeraldLabel(ChatColor.YELLOW+"구매가: "+h.buy));
        inv.setItem(SELL_LABEL, emeraldLabel(ChatColor.YELLOW+"판매가: "+h.sell));
        inv.setItem(TOGGLE_BULK_BUY,  barrel(ChatColor.GREEN+"대량 구매 "+(h.allowBulkBuy?"ON":"OFF")));
        inv.setItem(TOGGLE_BULK_SELL, barrel(ChatColor.GREEN+"대량 판매 "+(h.allowBulkSell?"ON":"OFF")));
        // 13번은 클릭/오픈 시에만 업데이트
    }

    private void saveAndExit(Player p, Inventory inv, PriceHolder h) {
        if (h.template == null && h.material == null) {
            p.sendMessage(ChatColor.RED + "아이템을 먼저 지정하세요. (13번 칸 클릭)");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        h.sell = Math.min(h.sell, h.buy);

        if (h.ref == null) {
            addItemEntry(h.shopKey,
                    (h.template!=null ? h.template.clone() : null),
                    (h.material!=null ? h.material : Material.AIR),
                    1, h.buy, h.sell, h.allowBulkBuy, h.allowBulkSell, h.targetSlot, h.returnPage);
        } else {
            // slot+page로 찾아 업데이트
            updateItemEntry(h.shopKey,
                    (h.template!=null ? h.template.clone() : null),
                    (h.material!=null ? h.material : Material.AIR),
                    1, h.buy, h.sell, h.allowBulkBuy, h.allowBulkSell, h.targetSlot, h.returnPage);
        }

        plugin.saveConfig(); plugin.reloadShops();
        this.config = plugin.getShopConfig();

        p.sendMessage(ChatColor.GREEN + "저장되었습니다. 구매 " + h.buy + " / 판매 " + h.sell);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.1f);

        Bukkit.getScheduler().runTask(plugin, () -> openRegister(p, h.shopKey, Math.max(0, h.returnPage)));
    }

    /* ========== CONFIG I/O (slot+page 기반) ========== */

    private void addItemEntry(String shopKey, ItemStack stack, Material mat, int amount, int buy, int sell,
                              boolean allowBulkBuy, boolean allowBulkSell, int slot, int page) {
        String base = "shops."+shopKey+".items";
        FileConfiguration conf = plugin.getConfig();
        List<Map<?, ?>> list = conf.getMapList(base);
        if (list == null) list = new ArrayList<>();

        Map<String,Object> m = new LinkedHashMap<>();
        m.put("slot", slot);
        m.put("page", Math.max(0, page));
        if (stack != null) {
            ItemStack toSave = stack.clone(); toSave.setAmount(1);
            m.put("stack", toSave);                 // ★ 메타 포함 아이템
            m.put("material", toSave.getType().name()); // 가독성/호환용
        } else {
            m.put("material", mat.name());
        }
        m.put("amount", Math.max(1, amount));
        m.put("baseBuyPrice", Math.max(1, buy));
        m.put("baseSellPrice", Math.max(1, Math.min(buy, sell)));
        m.put("allowBulkBuy", allowBulkBuy);
        m.put("allowBulkSell", allowBulkSell);

        list.add(m);
        conf.set(base, list);
    }

    @SuppressWarnings("unchecked")
    private void updateItemEntry(String shopKey, ItemStack stack, Material mat, int amount, int buy, int sell,
                                 boolean allowBulkBuy, boolean allowBulkSell, int slot, int page) {
        String base = "shops."+shopKey+".items";
        FileConfiguration conf = plugin.getConfig();
        List<Map<?, ?>> list = conf.getMapList(base);
        if (list == null) list = new ArrayList<>();

        boolean found = false;
        for (Object raw : list) {
            if (!(raw instanceof Map)) continue;
            Map<Object,Object> mm = (Map<Object,Object>) raw;
            int s  = asInt(mm.get("slot"), -1);
            int pg = asInt(mm.get("page"), 0);
            if (s == slot && Math.max(0, pg)==Math.max(0, page)) {
                if (stack != null) {
                    ItemStack toSave = stack.clone(); toSave.setAmount(1);
                    mm.put("stack", toSave);
                    mm.put("material", toSave.getType().name());
                } else {
                    mm.remove("stack");
                    mm.put("material", mat.name());
                }
                mm.put("amount", Math.max(1, amount));
                mm.put("baseBuyPrice", Math.max(1, buy));
                mm.put("baseSellPrice", Math.max(1, Math.min(buy, sell)));
                mm.put("allowBulkBuy", allowBulkBuy);
                mm.put("allowBulkSell", allowBulkSell);
                mm.put("slot", slot);
                mm.put("page", Math.max(0, page));
                found = true;
                break;
            }
        }
        if (!found) {
            addItemEntry(shopKey, stack, mat, amount, buy, sell, allowBulkBuy, allowBulkSell, slot, page);
        }
        conf.set(base, list);
    }

    @SuppressWarnings("unchecked")
    private void removeItemEntryBySlotPage(String shopKey, int slot, int page) {
        String base = "shops."+shopKey+".items";
        FileConfiguration conf = plugin.getConfig();
        List<Map<?, ?>> list = conf.getMapList(base);
        if (list == null) return;
        List<Map<?, ?>> out = new ArrayList<>();
        for (Object raw : list) {
            if (!(raw instanceof Map)) continue;
            Map<Object,Object> m = (Map<Object,Object>) raw;
            int s  = asInt(m.get("slot"), -1);
            int pg = asInt(m.get("page"), 0);
            if (s == slot && Math.max(0, pg)==Math.max(0, page)) {
                // skip (삭제)
            } else out.add((Map<?,?>) raw);
        }
        conf.set(base, out);
    }

    @SuppressWarnings("unchecked")
    private ItemStack loadTemplateFromConfig(String shopKey, int slot, int page){
        String base = "shops."+shopKey+".items";
        FileConfiguration conf = plugin.getConfig();
        List<Map<?, ?>> list = conf.getMapList(base);
        if (list == null) return null;
        for (Object raw : list) {
            if (!(raw instanceof Map)) continue;
            Map<Object,Object> m = (Map<Object,Object>) raw;
            int s  = asInt(m.get("slot"), -1);
            int pg = asInt(m.get("page"), 0);
            if (s == slot && Math.max(0, pg)==Math.max(0, page)) {
                Object obj = m.get("stack");
                if (obj instanceof ItemStack) {
                    ItemStack st = ((ItemStack) obj).clone(); st.setAmount(1); return st;
                }
                if (obj instanceof Map) {
                    try {
                        @SuppressWarnings("unchecked")
                        Map<String,Object> map = (Map<String,Object>) obj;
                        ItemStack st = ItemStack.deserialize(map);
                        if (st!=null){ st.setAmount(1); return st; }
                    } catch (Throwable ignored){}
                }
                return null;
            }
        }
        return null;
    }

    /* ========== UI 유틸 ========== */

    private void fill(Inventory inv, ItemStack it) { for (int i=0;i<inv.getSize();i++) inv.setItem(i, it); }

    private ItemStack blackPane() {
        ItemStack it = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta m = it.getItemMeta(); m.setDisplayName(" "); m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES); it.setItemMeta(m);
        return it;
    }
    private ItemStack redPane(String title) {
        ItemStack it = new ItemStack(Material.RED_STAINED_GLASS_PANE);
        ItemMeta m = it.getItemMeta(); m.setDisplayName(ChatColor.RED + (title==null?" ":title)); it.setItemMeta(m);
        return it;
    }
    private ItemStack spectral(String title){
        ItemStack it = new ItemStack(Material.SPECTRAL_ARROW);
        ItemMeta m = it.getItemMeta(); m.setDisplayName(ChatColor.YELLOW+title); it.setItemMeta(m);
        return it;
    }
    private ItemStack emeraldLabel(String title){
        ItemStack it = new ItemStack(Material.EMERALD);
        ItemMeta m = it.getItemMeta(); m.setDisplayName(title); it.setItemMeta(m);
        return it;
    }
    private ItemStack barrel(String title){
        ItemStack it = new ItemStack(Material.BARREL);
        ItemMeta m = it.getItemMeta(); m.setDisplayName(title); it.setItemMeta(m);
        return it;
    }
    private ItemStack barrier(String title){
        ItemStack it = new ItemStack(Material.BARRIER);
        ItemMeta m = it.getItemMeta(); m.setDisplayName(ChatColor.RED+title); it.setItemMeta(m);
        return it;
    }
    private ItemStack wool(Material mat, String title){
        ItemStack it = new ItemStack(mat);
        ItemMeta m = it.getItemMeta(); m.setDisplayName(title); it.setItemMeta(m);
        return it;
    }

    // 등록 화면 프리뷰: 템플릿 우선, 없으면 Material
    private ItemStack previewFor(String shopKey, ShopConfig.ShopItem si) {
        ItemStack tpl = loadTemplateFromConfig(shopKey, si.slot, Math.max(0, si.page));
        ItemStack it = (tpl != null ? tpl.clone() : new ItemStack(si.material, Math.max(1, si.amount)));
        ItemMeta m = it.getItemMeta();
        List<String> lore = (m.hasLore() && m.getLore()!=null)? new ArrayList<>(m.getLore()): new ArrayList<>();
        lore.add(ChatColor.YELLOW + "구매가: " + (int)si.baseBuyPrice);
        lore.add(ChatColor.YELLOW + "판매가: " + (int)si.baseSellPrice);
        lore.add(ChatColor.GRAY + "page=" + Math.max(0, si.page) + " slot=" + si.slot);
        lore.add(ChatColor.GRAY + "벌크구매=" + si.allowBulkBuy + " 벌크판매=" + si.allowBulkSell);
        m.setLore(lore);
        it.setItemMeta(m);
        return it;
    }

    private void placeStepButtons(Inventory inv, int[] slots, boolean isDec){
        for (int i=0;i<slots.length;i++){
            int s = slots[i];
            boolean even = (i % 2 == 0);
            Material mat = isDec ? (even? Material.RED_WOOL : Material.ORANGE_WOOL)
                    : (even? Material.GREEN_WOOL : Material.LIME_WOOL);
            String sign = isDec? "-" : "+";
            inv.setItem(s, wool(mat, ChatColor.YELLOW + sign + " " + STEPS[i]));
        }
    }
    private void clickFx(Player p){ p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f); }

    private int indexOf(int[] arr, int v){ for (int i=0;i<arr.length;i++) if (arr[i]==v) return i; return -1; }
    private int asInt(Object o, int def){ try{ return (o instanceof Number)? ((Number)o).intValue() : Integer.parseInt(String.valueOf(o)); }catch(Exception e){return def;} }

    /* ========== 홀더 ========== */
    static final class EditHolder implements InventoryHolder {
        final String shopKey; final int page;
        final Map<Integer,ShopConfig.ShopItem> slotMap = new HashMap<>();
        EditHolder(String shopKey, int page){
            this.shopKey = shopKey; this.page = Math.max(0, page);
        }
        @Override public Inventory getInventory(){ return null; }
    }

    static final class PriceHolder implements InventoryHolder {
        final String shopKey; final ShopConfig.ShopItem ref;
        final int targetSlot; final int returnPage;
        ItemStack template; Material material; int amount=1; int buy=10; int sell=10;
        boolean allowBulkBuy=true, allowBulkSell=true;
        PriceHolder(String shopKey, ShopConfig.ShopItem ref, int targetSlot, int returnPage){
            this.shopKey=shopKey; this.ref=ref; this.targetSlot=targetSlot; this.returnPage=Math.max(0, returnPage);
            if (ref!=null){
                this.material=ref.material; this.amount=1;
                this.allowBulkBuy=ref.allowBulkBuy; this.allowBulkSell=ref.allowBulkSell;
                // 가격 초기값
                this.buy = Math.max(1, (int)Math.round(ref.baseBuyPrice));
                this.sell= Math.max(1, Math.min((int)Math.round(ref.baseSellPrice), this.buy));
            }
        }
        @Override public Inventory getInventory(){ return null; }
    }
}
