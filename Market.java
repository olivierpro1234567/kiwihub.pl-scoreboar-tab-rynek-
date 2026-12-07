package pl.kiwihub;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class Market implements Listener {

    public enum Sort {
        NAJNOWSZE("Najnowsze"), NAJSTARSZE("Najstarsze"),
        NAJWYZSZEJ("Najwyższej ceny"), NAJNIZSZEJ("Najniższej ceny");

        final String label;
        Sort(String label) { this.label = label; }

        Sort next() { return values()[(ordinal() + 1) % values().length]; }
    }

    public static class Listing {
        final String id;
        final UUID seller;
        final String sellerName;
        final long price;
        final ItemStack item;
        final long time;

        Listing(String id, UUID seller, String sellerName, long price, ItemStack item, long time) {
            this.id = id; this.seller = seller; this.sellerName = sellerName;
            this.price = price; this.item = item; this.time = time;
        }
    }

    private static class Holder implements InventoryHolder {
        boolean own;
        int page;
        int pages;
        Sort sort;
        List<Listing> shown = new ArrayList<>();
        Inventory inv;

        @Override
        public Inventory getInventory() { return inv; }
    }

    private static final int PER_PAGE = 45;

    private final KiwiHub plugin;
    private final DataManager data;
    private final File file;
    private final List<Listing> listings = new ArrayList<>();

    public Market(KiwiHub plugin, DataManager data) {
        this.plugin = plugin;
        this.data = data;
        this.file = new File(plugin.getDataFolder(), "market.yml");
        load();
    }

    // ---------- zapis / odczyt ----------

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = cfg.getConfigurationSection("listings");
        if (sec == null) return;
        for (String id : sec.getKeys(false)) {
            ConfigurationSection s = sec.getConfigurationSection(id);
            if (s == null) continue;
            ItemStack item = s.getItemStack("item");
            String seller = s.getString("seller");
            if (item == null || seller == null) continue;
            try {
                listings.add(new Listing(id, UUID.fromString(seller), s.getString("sellerName", "?"),
                        s.getLong("price"), item, s.getLong("time")));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (Listing l : listings) {
            String p = "listings." + l.id + ".";
            cfg.set(p + "seller", l.seller.toString());
            cfg.set(p + "sellerName", l.sellerName);
            cfg.set(p + "price", l.price);
            cfg.set(p + "item", l.item);
            cfg.set(p + "time", l.time);
        }
        try {
            plugin.getDataFolder().mkdirs();
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Nie udało się zapisać market.yml: " + e.getMessage());
        }
    }

    // ---------- /wystaw ----------

    public void sell(Player p, String[] a) {
        if (a.length != 2) {
            p.sendMessage(Util.c("&cUżycie: &f/wystaw <ilość> <cena>"));
            return;
        }
        int amount;
        try {
            amount = Integer.parseInt(a[0]);
        } catch (NumberFormatException e) {
            p.sendMessage(Util.c("&cIlość musi być liczbą."));
            return;
        }
        long price = Util.parseAmount(a[1]);
        if (amount <= 0 || price <= 0) {
            p.sendMessage(Util.c("&cIlość i cena muszą być większe od zera."));
            return;
        }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            p.sendMessage(Util.c("&cMusisz trzymać przedmiot w ręce."));
            return;
        }
        if (amount > hand.getAmount()) {
            p.sendMessage(Util.c("&cMasz w ręce tylko &f" + hand.getAmount() + " &csztuk."));
            return;
        }
        int max = plugin.getConfig().getInt("max-ofert-na-gracza", 20);
        long mine = listings.stream().filter(l -> l.seller.equals(p.getUniqueId())).count();
        if (mine >= max) {
            p.sendMessage(Util.c("&cMożesz mieć maksymalnie &f" + max + " &caktywnych ofert."));
            return;
        }

        ItemStack sale = hand.clone();
        sale.setAmount(amount);
        if (hand.getAmount() == amount) {
            p.getInventory().setItemInMainHand(null);
        } else {
            hand.setAmount(hand.getAmount() - amount);
        }

        listings.add(new Listing(UUID.randomUUID().toString(), p.getUniqueId(), p.getName(),
                price, sale, System.currentTimeMillis()));
        save();
        p.sendMessage(Util.c("&aWystawiłeś &f" + amount + "x ").append(Component.translatable(sale.getType().translationKey()))
                .append(Util.c(" &aza &f" + Util.money(price) + "&a.")));
    }

    // ---------- GUI ----------

    public void open(Player p, boolean own, int page, Sort sort) {
        List<Listing> list = new ArrayList<>();
        for (Listing l : listings) {
            if (!own || l.seller.equals(p.getUniqueId())) list.add(l);
        }
        switch (sort) {
            case NAJNOWSZE -> list.sort((x, y) -> Long.compare(y.time, x.time));
            case NAJSTARSZE -> list.sort((x, y) -> Long.compare(x.time, y.time));
            case NAJWYZSZEJ -> list.sort((x, y) -> Long.compare(y.price, x.price));
            case NAJNIZSZEJ -> list.sort((x, y) -> Long.compare(x.price, y.price));
        }

        int pages = Math.max(1, (int) Math.ceil(list.size() / (double) PER_PAGE));
        page = Math.max(0, Math.min(page, pages - 1));

        Holder h = new Holder();
        h.own = own;
        h.page = page;
        h.pages = pages;
        h.sort = sort;

        String title = (own ? "Twoje aktywne przedmioty" : "Rynek") + " (" + (page + 1) + "/" + pages + ")";
        Inventory inv = Bukkit.createInventory(h, 54, Util.c("&2" + title));
        h.inv = inv;

        int from = page * PER_PAGE;
        for (int i = 0; i < PER_PAGE && from + i < list.size(); i++) {
            Listing l = list.get(from + i);
            h.shown.add(l);
            inv.setItem(i, display(l, p));
        }

        ItemStack filler = named(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 45; i < 54; i++) inv.setItem(i, filler);

        inv.setItem(45, named(Material.ARROW, "&aPoprzednia strona", "&7Strona &f" + (page + 1) + "&7/&f" + pages));
        inv.setItem(46, named(Material.BOOK, "&a&lJak wystawić przedmiot?!",
                "&7» Za każdy sprzedany przedmiot serwer",
                "&7» zabiera &f" + plugin.getConfig().getDouble("prowizja-rynek-procent", 2) + "% &7prowizji",
                "",
                "&7» Aby wystawić przedmiot użyj",
                "&7» komendy &f/wystaw <ilość> <cena>"));
        List<String> sortLore = new ArrayList<>();
        sortLore.add("&7» Wyświetlaj według:");
        for (Sort s : Sort.values()) {
            sortLore.add((s == sort ? "&a  ▸ &f&n" : "&7    ") + s.label);
        }
        sortLore.add("");
        sortLore.add("&a» Kliknij, aby przełączyć!");
        inv.setItem(47, named(Material.REPEATER, "&a&lSortowanie", sortLore.toArray(new String[0])));

        if (own) {
            inv.setItem(48, named(Material.CHEST, "&a&lWróć na rynek", "&a» Kliknij, aby przejść!"));
        } else {
            inv.setItem(48, named(Material.ENDER_CHEST, "&a&lTwoje aktywne przedmioty", "&a» Kliknij, aby przejść!"));
        }
        inv.setItem(49, named(Material.BARRIER, "&cZamknij!"));
        inv.setItem(53, named(Material.LIME_DYE, "&aNastępna strona", "&7Strona &f" + (page + 1) + "&7/&f" + pages));

        p.openInventory(inv);
    }

    private ItemStack display(Listing l, Player viewer) {
        ItemStack it = l.item.clone();
        ItemMeta meta = it.getItemMeta();
        List<Component> lore = meta.lore() != null ? new ArrayList<>(meta.lore()) : new ArrayList<>();
        lore.add(Util.ic(" "));
        lore.add(Util.ic("&aCena: &f" + Util.money(l.price)));
        lore.add(Util.ic("&aSprzedający: &f" + l.sellerName));
        lore.add(Util.ic(l.seller.equals(viewer.getUniqueId())
                ? "&c» Kliknij, aby zabrać z rynku!"
                : "&a» Kliknij, aby kupić!"));
        meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }

    private ItemStack named(Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Util.ic(name));
        if (lore.length > 0) {
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(Util.ic(s));
            meta.lore(l);
        }
        it.setItemMeta(meta);
        return it;
    }

    // ---------- kliknięcia ----------

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;

        int slot = e.getSlot();
        if (slot < PER_PAGE) {
            if (slot >= h.shown.size()) return;
            Listing l = h.shown.get(slot);
            if (l.seller.equals(p.getUniqueId())) {
                withdraw(p, l);
            } else {
                buy(p, l);
            }
            reopen(p, h);
            return;
        }

        switch (slot) {
            case 45 -> {
                if (h.page > 0) open(p, h.own, h.page - 1, h.sort);
            }
            case 53 -> {
                if (h.page < h.pages - 1) open(p, h.own, h.page + 1, h.sort);
            }
            case 47 -> open(p, h.own, 0, h.sort.next());
            case 48 -> open(p, !h.own, 0, h.sort);
            case 49 -> p.closeInventory();
            default -> { }
        }
    }

    private void reopen(Player p, Holder h) {
        Bukkit.getScheduler().runTask(plugin, () -> open(p, h.own, h.page, h.sort));
    }

    // ---------- kupno / zabranie oferty ----------

    private void withdraw(Player p, Listing l) {
        if (!listings.remove(l)) {
            p.sendMessage(Util.c("&cTa oferta nie jest już dostępna."));
            return;
        }
        giveItem(p, l.item);
        save();
        p.sendMessage(Util.c("&aZabrałeś swój przedmiot z rynku."));
    }

    private void buy(Player p, Listing l) {
        if (!listings.contains(l)) {
            p.sendMessage(Util.c("&cTa oferta nie jest już dostępna."));
            return;
        }
        PlayerData buyer = data.get(p);
        if (buyer.money < l.price) {
            p.sendMessage(Util.c("&cNie stać Cię na to! Potrzebujesz &f" + Util.money(l.price)
                    + "&c, a masz &f" + Util.money(buyer.money) + "&c."));
            return;
        }

        buyer.money -= l.price;
        double pct = plugin.getConfig().getDouble("prowizja-rynek-procent", 2);
        long fee = Math.round(l.price * pct / 100.0);
        long gain = l.price - fee;

        PlayerData seller = data.byUuid(l.seller);
        if (seller != null) seller.money += gain;

        listings.remove(l);
        giveItem(p, l.item);
        save();

        p.sendMessage(Util.c("&aKupiłeś &f" + l.item.getAmount() + "x ")
                .append(Component.translatable(l.item.getType().translationKey()))
                .append(Util.c(" &aza &f" + Util.money(l.price) + "&a.")));

        Player sellerOnline = Bukkit.getPlayer(l.seller);
        if (sellerOnline != null) {
            sellerOnline.sendMessage(Util.c("&f" + p.getName() + " &akupił Twój przedmiot. Zarobiłeś &f"
                    + Util.money(gain) + " &7(prowizja " + Util.money(fee) + ")"));
        }
    }

    private void giveItem(Player p, ItemStack item) {
        Map<Integer, ItemStack> left = p.getInventory().addItem(item.clone());
        for (ItemStack rest : left.values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), rest);
        }
    }
}
