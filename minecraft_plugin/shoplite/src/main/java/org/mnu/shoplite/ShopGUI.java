package org.mnu.shoplite;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.ItemFlag;

import java.util.*;

public class ShopGUI implements Listener {

    private final ShopLitePlugin plugin;
    private ShopConfig cfg;
    private final Economy economy;          // nullable
    private final PricingEngine pricing;    // nullable
    private final StatsService stats;       // nullable

    // ===== 레이아웃(0-기반) =====
    private static final List<Integer> ITEM_SLOTS = Arrays.asList(
            1,2,3,4,5,6,7,
            19,20,21,22,23,24,25,
            37,38,39,40,41,42,43
    );
    private static final int PREV_SLOT = 45; // 분광 화살
    private static final int NEXT_SLOT = 53; // 분광 화살

    public ShopGUI(ShopLitePlugin plugin, ShopConfig cfg, PricingEngine pricing) {
        this(plugin, cfg, null, pricing, null);
    }
    public ShopGUI(ShopLitePlugin plugin, ShopConfig cfg, Economy economy, PricingEngine pricing, StatsService stats) {
        this.plugin = plugin;
        this.cfg = cfg;
        this.economy = economy;
        this.pricing = pricing;
        this.stats = stats;
    }

    /* ===================== PUBLIC API ===================== */

    public void open(Player p, String shopKey) { openWithTitle(p, shopKey, null); }

    public void openWithTitle(Player p, String shopKey, String title) {
        ShopConfig.Shop shop = cfg.getShop(shopKey);
        if (shop == null) { p.sendMessage(ChatColor.RED+"상점 없음: "+shopKey); return; }
        String useTitle = title != null ? title : shop.title;
        openPage(p, shop, useTitle, 0);
    }

    /* ===================== 내부 로직 ===================== */

    private void openPage(Player p, ShopConfig.Shop shop, String title, int page){
        Inventory inv = Bukkit.createInventory(new Holder(shop.key, page), 54, title);

        // 배경: 검은색 판유리
        fill(inv, blackPane());

        // 아이템 영역: 빈칸(null)
        for (int s : ITEM_SLOTS) inv.setItem(s, null);

        // 이 페이지의 아이템만 표시 (slot 그대로 사용)
        for (ShopConfig.ShopItem si : shop.items) {
            int ip = Math.max(0, si.page);
            if (ip != page) continue;
            if (ITEM_SLOTS.contains(si.slot)) {
                inv.setItem(si.slot, renderItem(shop, si));
            }
        }

        // 페이지 네비게이션
        int maxPage = 0;
        for (ShopConfig.ShopItem it : shop.items) maxPage = Math.max(maxPage, Math.max(0, it.page));
        int total = Math.max(1, maxPage+1);

        inv.setItem(PREV_SLOT, nav(ChatColor.YELLOW + "이전 ("+(page+1)+"/"+Math.max(total, page+1)+")"));
        inv.setItem(NEXT_SLOT, nav(ChatColor.YELLOW + "다음 ("+(page+1)+"/"+Math.max(total, page+1)+")"));

        p.openInventory(inv);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
    }

    private void fill(Inventory inv, ItemStack it){ for(int i=0;i<inv.getSize();i++) inv.setItem(i, it); }
    private ItemStack blackPane(){
        ItemStack it = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta m = it.getItemMeta(); m.setDisplayName(" "); m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES); it.setItemMeta(m);
        return it;
    }
    private ItemStack nav(String title){
        ItemStack it = new ItemStack(Material.SPECTRAL_ARROW);
        ItemMeta m = it.getItemMeta(); m.setDisplayName(title); it.setItemMeta(m);
        return it;
    }

    private ItemStack renderItem(ShopConfig.Shop shop, ShopConfig.ShopItem si){
        // 템플릿(메타 포함) 우선, 없으면 Material로
        ItemStack base = getTemplateFromConfig(shop.key, si.slot, Math.max(0, si.page));
        if (base != null) {
            base = base.clone();
            base.setAmount(Math.max(1, si.amount));
        } else {
            base = new ItemStack(si.material, Math.max(1, si.amount));
        }

        ItemMeta m = base.getItemMeta();
        List<String> lore = (m.hasLore() && m.getLore()!=null)? new ArrayList<>(m.getLore()): new ArrayList<>();

        double unitBuy, unitSell;
        if (pricing != null) {
            double[] cur = pricing.currentPrices(shop.key, shop, si);
            unitBuy = Math.max(1, Math.round(cur[0]));
            unitSell= Math.max(1, Math.round(cur[1]));
        } else {
            unitBuy = Math.max(1, Math.round(si.baseBuyPrice));
            unitSell= Math.max(1, Math.round(si.baseSellPrice));
        }

        lore.add(ChatColor.YELLOW+"구매가: " + (int)unitBuy);
        lore.add(ChatColor.YELLOW+"판매가: " + (int)unitSell);
        if (si.allowBulkBuy || si.allowBulkSell) {
            lore.add(ChatColor.GRAY+"Shift-클릭: 64개 단위 대량 거래");
        }
        lore.add(ChatColor.DARK_GRAY+"page="+Math.max(0, si.page)+" slot="+si.slot);
        m.setLore(lore);
        base.setItemMeta(m);
        return base;
    }

    /* ===================== HANDLERS ===================== */

    @EventHandler
    public void onClick(InventoryClickEvent e){
        if (!(e.getWhoClicked() instanceof Player)) return;
        Player p = (Player)e.getWhoClicked();
        Inventory top = e.getView().getTopInventory(); if (top==null) return;
        int raw = e.getRawSlot();
        if (raw >= top.getSize()) return;

        if (top.getHolder() instanceof Holder) {
            Holder h = (Holder) top.getHolder();
            e.setCancelled(true);

            ShopConfig.Shop shop = cfg.getShop(h.shopKey);
            if (shop==null) return;

            // 페이지 네비
            if (raw == PREV_SLOT || raw == NEXT_SLOT) {
                int maxPage = 0; for (ShopConfig.ShopItem it : shop.items) maxPage = Math.max(maxPage, Math.max(0, it.page));

                if (raw == PREV_SLOT) {
                    int prev = Math.max(0, h.page-1);
                    if (prev == h.page) { p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f); return; }
                    openPage(p, shop, e.getView().getTitle(), prev);
                } else {
                    int next = h.page + 1;
                    boolean canNext = next <= maxPage;
                    if (!canNext) { p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f); return; }
                    openPage(p, shop, e.getView().getTitle(), next);
                }
                return;
            }

            // 아이템 클릭: 좌클=구매, 우클=판매
            if (!ITEM_SLOTS.contains(raw)) return;
            ItemStack clicked = top.getItem(raw);
            if (clicked==null || clicked.getType()==Material.AIR) return;

            ShopConfig.ShopItem si = findItemBySlotAndPage(shop.items, raw, h.page);
            if (si==null) return;

            boolean bulk = (e.getClick()== ClickType.SHIFT_LEFT || e.getClick()==ClickType.SHIFT_RIGHT);
            int amount = bulk? 64 : 1;

            if (e.getClick().isLeftClick()) buy(p, shop, si, amount);
            else if (e.getClick().isRightClick()) sell(p, shop, si, amount);
        }
    }

    @EventHandler public void onDrag(InventoryDragEvent e){
        if (e.getInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }
    @EventHandler public void onClose(InventoryCloseEvent e){ }

    /* ===================== TRADE LOGIC ===================== */

    private ShopConfig.ShopItem findItemBySlotAndPage(List<ShopConfig.ShopItem> list, int slot, int page){
        for (ShopConfig.ShopItem it : list) if (it.slot == slot && Math.max(0,it.page)==page) return it;
        return null;
    }

    private void buy(Player p, ShopConfig.Shop shop, ShopConfig.ShopItem si, int amount){
        double unit = pricing!=null ? Math.round(pricing.currentPrices(shop.key, shop, si)[0]) : Math.round(si.baseBuyPrice);
        unit = Math.max(1, unit);

        if (amount==64 && !si.allowBulkBuy) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            p.sendMessage(ChatColor.RED + "이 아이템은 대량 구매가 비활성화되어 있습니다.");
            return;
        }
        double price = unit * amount;
        if (economy != null) {
            if (economy.getBalance(p) < price) {
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                p.sendMessage(ChatColor.RED + "잔액이 부족합니다. 필요: " + (int)price);
                return;
            }
            economy.withdrawPlayer(p, price);
        }

        ItemStack template = getTemplateFromConfig(shop.key, si.slot, Math.max(0, si.page));
        if (template != null) addItemsFromTemplate(p, template, amount);
        else addItems(p, si.material, amount);

        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
    }

    private void sell(Player p, ShopConfig.Shop shop, ShopConfig.ShopItem si, int amount){
        double unit = pricing!=null ? Math.round(pricing.currentPrices(shop.key, shop, si)[1]) : Math.round(si.baseSellPrice);
        unit = Math.max(1, unit);

        if (amount==64 && !si.allowBulkSell) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            p.sendMessage(ChatColor.RED + "이 아이템은 대량 판매가 비활성화되어 있습니다.");
            return;
        }

        ItemStack template = getTemplateFromConfig(shop.key, si.slot, Math.max(0, si.page));
        int has;
        if (template != null) has = countSimilarItems(p, template);
        else has = countItems(p, si.material);

        if (has < amount) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            p.sendMessage(ChatColor.RED + "인벤토리에 해당 아이템이 " + amount + "개 필요합니다.");
            return;
        }

        if (template != null) takeSimilarItems(p, template, amount);
        else takeItems(p, si.material, amount);

        double money = unit * amount;
        if (economy!=null) economy.depositPlayer(p, money);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 0.9f);
    }

    /* ===== Material 모드 ===== */
    private int countItems(Player p, Material m){
        int n=0;
        for (ItemStack st : p.getInventory().getContents()){
            if (st!=null && st.getType()==m) n+=st.getAmount();
        }
        return n;
    }
    private void takeItems(Player p, Material m, int amount){
        ItemStack[] cont = p.getInventory().getContents();
        int need = amount;
        for (int i=0;i<cont.length && need>0;i++){
            ItemStack st = cont[i];
            if (st==null || st.getType()!=m) continue;
            int take = Math.min(need, st.getAmount());
            st.setAmount(st.getAmount()-take);
            if (st.getAmount()<=0) cont[i]=null;
            need -= take;
        }
        p.getInventory().setContents(cont); p.updateInventory();
    }
    private void addItems(Player p, Material m, int amount){
        while (amount>0){ int give=Math.min(64, amount); p.getInventory().addItem(new ItemStack(m, give)); amount-=give; }
        p.updateInventory();
    }

    /* ===== 템플릿(메타 포함) 모드 ===== */
    private int countSimilarItems(Player p, ItemStack template){
        int n=0;
        for (ItemStack st : p.getInventory().getContents()){
            if (st!=null && st.isSimilar(template)) n+=st.getAmount();
        }
        return n;
    }
    private void takeSimilarItems(Player p, ItemStack template, int amount){
        ItemStack[] cont = p.getInventory().getContents();
        int need = amount;
        for (int i=0;i<cont.length && need>0;i++){
            ItemStack st = cont[i];
            if (st==null || !st.isSimilar(template)) continue;
            int take = Math.min(need, st.getAmount());
            st.setAmount(st.getAmount()-take);
            if (st.getAmount()<=0) cont[i]=null;
            need -= take;
        }
        p.getInventory().setContents(cont); p.updateInventory();
    }
    private void addItemsFromTemplate(Player p, ItemStack template, int amount){
        while (amount>0){
            int give = Math.min(64, amount);
            ItemStack clone = template.clone();
            clone.setAmount(give);
            p.getInventory().addItem(clone);
            amount -= give;
        }
        p.updateInventory();
    }

    /* ===== config에서 템플릿 불러오기 (slot+page로 매칭) ===== */
    @SuppressWarnings("unchecked")
    private ItemStack getTemplateFromConfig(String shopKey, int slot, int page){
        FileConfiguration conf = plugin.getConfig();
        List<Map<?, ?>> list = conf.getMapList("shops."+shopKey+".items");
        if (list == null) return null;
        for (Object raw : list) {
            if (!(raw instanceof Map)) continue;
            Map<Object,Object> m = (Map<Object,Object>) raw;
            int s  = asInt(m.get("slot"), -1);
            int pg = asInt(m.get("page"), 0);
            if (s == slot && Math.max(0, pg)==Math.max(0, page)) {
                Object obj = m.get("stack"); // 직렬화된 ItemStack
                if (obj instanceof ItemStack) {
                    ItemStack st = ((ItemStack) obj).clone(); st.setAmount(1); return st;
                }
                if (obj instanceof Map) {
                    try {
                        Map<String,Object> map = (Map<String,Object>) obj;
                        ItemStack st = ItemStack.deserialize(map);
                        if (st != null){ st.setAmount(1); return st; }
                    } catch (Throwable ignored) {}
                }
                return null;
            }
        }
        return null;
    }

    private int asInt(Object o, int def){ try{ return (o instanceof Number)? ((Number)o).intValue() : Integer.parseInt(String.valueOf(o)); }catch(Exception e){return def;} }

    /* ===================== HOLDER ===================== */
    static final class Holder implements InventoryHolder {
        final String shopKey; final int page;
        Holder(String key, int page){ this.shopKey = key; this.page = Math.max(0,page); }
        @Override public Inventory getInventory(){ return null; }
    }
}
