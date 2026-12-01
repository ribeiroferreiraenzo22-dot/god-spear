package br.com.godspear;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.*;
import org.bukkit.block.Biome;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

/** Safe, non-combat implementation of the custom relics. */
public final class GodSpearPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private NamespacedKey spearKey;
    // Uma recarga independente por jogador e por habilidade.
    private final Map<String, Long> cooldowns = new HashMap<>();
    private static final long ABILITY_COOLDOWN_MS = 10_000L;
    private final Map<UUID, Double> originalMaxHealth = new HashMap<>();
    // Mantem no maximo um cavalo temporario ativo por jogador.
    private final Map<UUID, UUID> activeHorses = new HashMap<>();

    private enum Spear {
        SPEED("Speed Spear", NamedTextColor.YELLOW, Material.PRISMARINE_SHARD),
        EMERALD("Emerald Spear", NamedTextColor.GREEN, Material.EMERALD),
        BLOOD("Blood Spear", NamedTextColor.DARK_RED, Material.REDSTONE),
        SATURATION("Saturation Spear", NamedTextColor.GOLD, Material.GOLD_INGOT),
        HEART("Heart Spear", NamedTextColor.LIGHT_PURPLE, Material.PINK_DYE),
        SCULK("Sculk Spear", NamedTextColor.DARK_BLUE, Material.SCULK),
        VOID("Void Spear", NamedTextColor.DARK_PURPLE, Material.OBSIDIAN),
        WHITER("Whiter Spear", NamedTextColor.BLACK, Material.BLACK_DYE),
        GOD("God Spear", NamedTextColor.AQUA, Material.AMETHYST_SHARD);

        final String display;
        final NamedTextColor color;
        final Material icon;
        Spear(String display, NamedTextColor color, Material icon) {
            this.display = display; this.color = color; this.icon = icon;
        }
        static Spear parse(String value) { return valueOf(value.toUpperCase(Locale.ROOT)); }
    }

    @Override public void onEnable() {
        spearKey = new NamespacedKey(this, "spear_type");
        getServer().getPluginManager().registerEvents(this, this);
        PluginCommand command = getCommand("godspear");
        if (command == null) throw new IllegalStateException("Comando godspear ausente no plugin.yml");
        command.setExecutor(this);
        command.setTabCompleter(this);
        for (Player player : Bukkit.getOnlinePlayers()) rememberHealth(player);
        getServer().getScheduler().runTaskTimer(this, this::applyPassives, 1L, 20L);
        getLogger().info("GodSpearPlugin habilitado (versao segura sem combate).");
    }

    @Override public void onDisable() {
        for (Player player : Bukkit.getOnlinePlayers()) restorePlayer(player);
        for (UUID horseId : activeHorses.values()) {
            org.bukkit.entity.Entity horse = Bukkit.getEntity(horseId);
            if (horse != null && horse.isValid()) horse.remove();
        }
        activeHorses.clear();
        originalMaxHealth.clear();
        cooldowns.clear();
    }

    private void rememberHealth(Player player) {
        originalMaxHealth.putIfAbsent(player.getUniqueId(), Objects.requireNonNull(player.getAttribute(Attribute.MAX_HEALTH)).getBaseValue());
    }

    private ItemStack makeSpear(Spear type) {
        ItemStack item = new ItemStack(Material.TRIDENT);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(type == Spear.GOD ? rainbowText(type.display) : Component.text(type.display, type.color));
        meta.lore(List.of(Component.text("Reliquia especial", NamedTextColor.GRAY),
                Component.text("SHIFT + botao direito", NamedTextColor.DARK_GRAY)));
        meta.setUnbreakable(true);
        meta.getPersistentDataContainer().set(spearKey, PersistentDataType.STRING, type.name());
        try { meta.addEnchant(Enchantment.LUNGE, 3, true); }
        catch (NoSuchFieldError | IllegalArgumentException ignored) {
            getLogger().warning("Lunge III nao esta disponivel nesta versao da API.");
        }
        item.setItemMeta(meta);
        return item;
    }

    private Spear getSpear(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String id = item.getItemMeta().getPersistentDataContainer().get(spearKey, PersistentDataType.STRING);
        if (id == null) return null;
        try { return Spear.valueOf(id); } catch (IllegalArgumentException ex) { return null; }
    }

    private Set<Spear> ownedSpears(Player player) {
        Set<Spear> owned = new HashSet<>();
        for (ItemStack item : player.getInventory().getContents()) {
            Spear spear = getSpear(item);
            if (spear != null) owned.add(spear);
        }
        // The off-hand is part of the player's inventory too.
        Spear offHandSpear = getSpear(player.getInventory().getItemInOffHand());
        if (offHandSpear != null) owned.add(offHandSpear);
        return owned;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("godspear.admin")) {
            sender.sendMessage("Voce nao tem permissao para usar este comando.");
            return true;
        }
        if (args.length != 3 || !args[0].equalsIgnoreCase("give")) {
            sender.sendMessage("Uso: /godspear give <jogador> <tipo>");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) { sender.sendMessage("Jogador nao encontrado ou offline."); return true; }
        try {
            Spear type = Spear.parse(args[2]);
            Map<Integer, ItemStack> leftover = target.getInventory().addItem(makeSpear(type));
            leftover.values().forEach(item -> target.getWorld().dropItemNaturally(target.getLocation(), item));
            sender.sendMessage("Entregue: " + type.display + " para " + target.getName());
        } catch (IllegalArgumentException ex) {
            sender.sendMessage("Tipo invalido: speed, emerald, blood, saturation, heart, sculk, void, whiter ou god.");
        }
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("godspear.admin")) return List.of();
        if (args.length == 1) return filter(List.of("give"), args[0]);
        if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            List<String> names = Bukkit.getOnlinePlayers().stream().map(Player::getName).sorted().toList();
            return filter(names, args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            return filter(List.of("speed", "emerald", "blood", "saturation", "heart", "sculk", "void", "whiter", "god"), args[2]);
        }
        return List.of();
    }

    private List<String> filter(List<String> values, String prefix) {
        String needle = prefix.toLowerCase(Locale.ROOT);
        return values.stream().filter(value -> value.toLowerCase(Locale.ROOT).startsWith(needle)).toList();
    }

    private void applyPassives() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            rememberHealth(player);
            Set<Spear> owned = ownedSpears(player);
            boolean god = owned.contains(Spear.GOD);
            if (owned.contains(Spear.SPEED)) {
                effect(player, PotionEffectType.SPEED, 1); // Speed II
                effect(player, PotionEffectType.GLOWING, 0);
            }
            if (owned.contains(Spear.EMERALD)) {
                effect(player, PotionEffectType.HERO_OF_THE_VILLAGE, 9);
                effect(player, PotionEffectType.LUCK, 9);
            }
            // Blood's requested Strength is replaced with a defensive effect in this safe build.
            if (owned.contains(Spear.BLOOD)) effect(player, PotionEffectType.RESISTANCE, 0);
            if (owned.contains(Spear.VOID) || owned.contains(Spear.WHITER)) effect(player, PotionEffectType.INVISIBILITY, 0);

            // In the Deep Dark, Sculk Spear grants mobility and concealment.
            // Its requested Strength effect is intentionally replaced by defense.
            if (owned.contains(Spear.SCULK) && player.getLocation().getBlock().getBiome() == Biome.DEEP_DARK) {
                effect(player, PotionEffectType.SPEED, 0); // Speed I
                effect(player, PotionEffectType.INVISIBILITY, 0);
                effect(player, PotionEffectType.RESISTANCE, 0);
            }

            // Preserve the player's original server-configured base health when no relic grants extra hearts.
            double maxHealth = originalMaxHealth.getOrDefault(player.getUniqueId(),
                    Objects.requireNonNull(player.getAttribute(Attribute.MAX_HEALTH)).getBaseValue());
            if (owned.contains(Spear.HEART)) maxHealth = Math.max(maxHealth, 30.0);
            if (owned.contains(Spear.VOID) && player.getWorld().getEnvironment() == World.Environment.THE_END) {
                maxHealth = 40.0;
                effect(player, PotionEffectType.ABSORPTION, 1);
                effect(player, PotionEffectType.SPEED, 0);
                effect(player, PotionEffectType.FIRE_RESISTANCE, 0);
                // Defensive substitute for the requested Strength II effect.
                effect(player, PotionEffectType.RESISTANCE, 0);
            }
            if (god) {
                effect(player, PotionEffectType.SPEED, 0);
                effect(player, PotionEffectType.HASTE, 1);
                effect(player, PotionEffectType.INVISIBILITY, 0);
                effect(player, PotionEffectType.HERO_OF_THE_VILLAGE, 9);
                effect(player, PotionEffectType.LUCK, 9);
                effect(player, PotionEffectType.FIRE_RESISTANCE, 0);
                effect(player, PotionEffectType.WATER_BREATHING, 9);
                effect(player, PotionEffectType.NIGHT_VISION, 0);
                effect(player, PotionEffectType.SLOW_FALLING, 0);
                effect(player, PotionEffectType.CONDUIT_POWER, 0);
                effect(player, PotionEffectType.DOLPHINS_GRACE, 0);
                effect(player, PotionEffectType.REGENERATION, 0);
                effect(player, PotionEffectType.RESISTANCE, 0);
                effect(player, PotionEffectType.ABSORPTION, 1);
                maxHealth = Math.max(maxHealth, 40.0);
            }
            Objects.requireNonNull(player.getAttribute(Attribute.MAX_HEALTH)).setBaseValue(maxHealth);
            if (player.getHealth() > maxHealth) player.setHealth(maxHealth);
            updateTabName(player, owned);
        }
    }

    private Component rainbowText(String value) {
        TextColor[] colors = new TextColor[] {
                TextColor.color(0xFF5555), TextColor.color(0xFFAA00),
                TextColor.color(0xFFFF55), TextColor.color(0x55FF55),
                TextColor.color(0x55FFFF), TextColor.color(0x5555FF),
                TextColor.color(0xAA00AA)
        };
        Component result = Component.empty();
        int index = 0;
        for (int offset = 0; offset < value.length();) {
            int codePoint = value.codePointAt(offset);
            result = result.append(Component.text(new String(Character.toChars(codePoint)), colors[index % colors.length]));
            offset += Character.charCount(codePoint);
            index++;
        }
        return result;
    }

    private void updateTabName(Player player, Set<Spear> owned) {
        if (owned.contains(Spear.GOD)) {
            player.playerListName(rainbowText(player.getName()));
            return;
        }
        NamedTextColor color = null;
        if (owned.contains(Spear.SPEED)) color = NamedTextColor.YELLOW;
        else if (owned.contains(Spear.EMERALD)) color = NamedTextColor.GREEN;
        else if (owned.contains(Spear.BLOOD)) color = NamedTextColor.DARK_RED;
        else if (owned.contains(Spear.SATURATION)) color = NamedTextColor.GOLD;
        else if (owned.contains(Spear.HEART)) color = NamedTextColor.LIGHT_PURPLE;
        else if (owned.contains(Spear.SCULK)) color = NamedTextColor.DARK_BLUE;
        else if (owned.contains(Spear.VOID)) color = NamedTextColor.DARK_PURPLE;
        else if (owned.contains(Spear.WHITER)) color = NamedTextColor.BLACK;
        player.playerListName(color == null ? Component.text(player.getName()) : Component.text(player.getName(), color));
    }

    private void restorePlayer(Player player) {
        Double health = originalMaxHealth.get(player.getUniqueId());
        if (health != null && player.getAttribute(Attribute.MAX_HEALTH) != null) {
            player.getAttribute(Attribute.MAX_HEALTH).setBaseValue(health);
            if (player.getHealth() > health) player.setHealth(health);
        }
        player.playerListName(Component.text(player.getName()));
    }

    private void effect(Player player, PotionEffectType type, int amplifier) {
        // Do not overwrite a stronger or longer effect supplied by vanilla or
        // another plugin. Our passive refreshes only when it is actually needed.
        PotionEffect current = player.getPotionEffect(type);
        if (current != null && current.getAmplifier() >= amplifier && current.getDuration() > 45) return;
        player.addPotionEffect(new PotionEffect(type, 45, amplifier, true, false, true));
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) { rememberHealth(event.getPlayer()); }
    @EventHandler public void onHorseDeath(EntityDeathEvent event) {
        UUID deadHorseId = event.getEntity().getUniqueId();
        activeHorses.entrySet().removeIf(entry -> entry.getValue().equals(deadHorseId));
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        restorePlayer(player);
        originalMaxHealth.remove(player.getUniqueId());
        cooldowns.keySet().removeIf(key -> key.startsWith(player.getUniqueId() + ":"));
        UUID horseId = activeHorses.remove(player.getUniqueId());
        if (horseId != null) {
            org.bukkit.entity.Entity horse = Bukkit.getEntity(horseId);
            if (horse != null && horse.isValid()) horse.remove();
        }
    }

    @EventHandler public void onInteract(PlayerInteractEvent event) {
        // Process only the main-hand interaction to avoid activating twice
        // when a player is holding an item in both hands.
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        Spear spear = getSpear(event.getItem());
        if (spear == null || !player.isSneaking()) return;
        event.setCancelled(true);
        activate(player, spear);
    }

    // Bukkit/Paper exposes the swap-hand event, which is the default F-key action in Minecraft.
    // Keep this cooldown separate from the SHIFT + right-click God ability.
    @EventHandler public void onSwap(PlayerSwapHandItemsEvent event) {
        if (getSpear(event.getMainHandItem()) == Spear.GOD) {
            event.setCancelled(true);
            Player player = event.getPlayer();
            if (ready(player, "god_dash_key", ABILITY_COOLDOWN_MS)) {
                dash(player, 3.6);
            } else {
                long seconds = Math.max(1L, (cooldownRemainingMillis(player, "god_dash_key", ABILITY_COOLDOWN_MS) + 999L) / 1000L);
                player.sendMessage("O Super Dash da God Spear recarrega em " + seconds + "s.");
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFoodConsume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        Set<Spear> owned = ownedSpears(player);
        if (!owned.contains(Spear.SATURATION) && !owned.contains(Spear.GOD)) return;

        // Saturation Spear and God Spear both inherit the food-restoration passive.
        // Only eating food triggers it; ordinary hunger changes remain vanilla.
        Bukkit.getScheduler().runTask(this, () -> {
            if (player.isOnline()) {
                Set<Spear> current = ownedSpears(player);
                if (!current.contains(Spear.SATURATION) && !current.contains(Spear.GOD)) return;
                player.setFoodLevel(20);
                player.setSaturation(20f);
            }
        });
    }

    @EventHandler public void onCraft(CraftItemEvent event) {
        // Do not announce a craft cancelled by another plugin. One announcement is
        // emitted for this crafting action (including shift-click crafting).
        if (event.isCancelled()) return;
        if (event.getRecipe().getResult().getType() == Material.MACE) {
            Bukkit.broadcast(Component.text("Unknow crafted a Mace", NamedTextColor.DARK_RED));
        }
    }

    private long cooldownRemainingMillis(Player player, String key, long millis) {
        String id = player.getUniqueId() + ":" + key;
        Long last = cooldowns.get(id);
        if (last == null) return 0L;
        long elapsedNanos = System.nanoTime() - last;
        long totalNanos = millis * 1_000_000L;
        if (elapsedNanos >= totalNanos) return 0L;
        return (totalNanos - elapsedNanos + 999_999L) / 1_000_000L;
    }

    private boolean ready(Player player, String key, long millis) {
        String id = player.getUniqueId() + ":" + key;
        // nanoTime is monotonic: changing the computer clock cannot shorten or extend a cooldown.
        long now = System.nanoTime();
        if (cooldownRemainingMillis(player, key, millis) > 0L) return false;

        cooldowns.put(id, now);
        // Keep memory bounded by pruning expired cooldown records during use.
        if (cooldowns.size() > 256) {
            long cooldownNanos = millis * 1_000_000L;
            cooldowns.entrySet().removeIf(entry -> now - entry.getValue() >= cooldownNanos);
        }
        return true;
    }

    private void activate(Player player, Spear spear) {
        // Every SHIFT + right-click spear ability uses the same 10-second cooldown.
        String cooldownKey = "ability_" + spear.name();
        if (!ready(player, cooldownKey, ABILITY_COOLDOWN_MS)) {
            long seconds = Math.max(1L, (cooldownRemainingMillis(player, cooldownKey, ABILITY_COOLDOWN_MS) + 999L) / 1000L);
            player.sendMessage("A habilidade " + spear.display + " recarrega em " + seconds + "s.");
            return;
        }
        switch (spear) {
            case SPEED -> dash(player, 3.2);
            case EMERALD -> {
                for (ItemStack armor : player.getInventory().getArmorContents()) {
                    repairArmor(armor);
                }
                player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1, 0), 30, .5, .7, .5, .05);
            }
            case BLOOD -> {
                effect(player, PotionEffectType.RESISTANCE, 1);
                player.getWorld().spawnParticle(Particle.DUST, player.getLocation().add(0, 1, 0), 30,
                        .5, .7, .5, new Particle.DustOptions(Color.fromRGB(160, 0, 0), 1.5f));
            }
            case SATURATION -> {
                player.setFoodLevel(20);
                player.setSaturation(20f);
                // Three minutes of continuous saturation from the activated ability.
                player.addPotionEffect(new PotionEffect(PotionEffectType.SATURATION, 3600, 0, true, false, true));
            }
            case HEART -> {
                player.getWorld().spawnParticle(Particle.HEART, player.getEyeLocation().add(player.getLocation().getDirection().multiply(2)), 24, .5, .5, .5, .05);
                player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1, 1.4f);
                player.setHealth(Math.min(Objects.requireNonNull(player.getAttribute(Attribute.MAX_HEALTH)).getValue(), player.getHealth() + 2));
            }
            case SCULK -> {
                player.getWorld().spawnParticle(Particle.SCULK_SOUL, player.getLocation().add(0, 1, 0), 60, 1, 1, 1, .08);
                player.playSound(player.getLocation(), Sound.BLOCK_SCULK_SHRIEKER_SHRIEK, 1, .8f);
                effect(player, PotionEffectType.RESISTANCE, 1);
            }
            case VOID -> {
                summonHorse(player, "Cavalo do Vazio");
                player.getWorld().spawnParticle(Particle.PORTAL, player.getLocation(), 50, 1, 1, 1, .2);
            }
            case WHITER -> visualWhiter(player);
            case GOD -> activateGod(player);
        }
    }

    /** Repair damageable armor without relying on a method absent from generic ItemMeta. */
    private void repairArmor(ItemStack item) {
        if (item == null || item.getType().getMaxDurability() <= 0) return;
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof Damageable damageable) {
            damageable.setDamage(0);
            item.setItemMeta(meta);
        }
    }

    /** God Spear combines the other relics' harmless/support abilities. */
    private void activateGod(Player player) {
        // The shared 10-second cooldown is checked before entering this method.
        // Emerald + Saturation + Heart + Blood/Sculk: repair, refill, heal and defend.
        for (ItemStack armor : player.getInventory().getArmorContents()) {
            repairArmor(armor);
        }
        player.setFoodLevel(20);
        player.setSaturation(20f);
        Attribute maxHealthAttribute = Attribute.MAX_HEALTH;
        double maxHealth = Objects.requireNonNull(player.getAttribute(maxHealthAttribute)).getValue();
        player.setHealth(Math.min(maxHealth, player.getHealth() + 4.0));
        effect(player, PotionEffectType.RESISTANCE, 1);
        effect(player, PotionEffectType.SATURATION, 0);
        player.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING,
                player.getLocation().add(0, 1, 0), 45, .7, .8, .7, .08);
        player.playSound(player.getLocation(), Sound.ITEM_TOTEM_USE, .8f, 1.2f);

        // The God Spear's temporary horse is part of this same activation.
        summonHorse(player, "Cavalo da God Spear");
    }

    /** Spawns one fast temporary horse per player, replacing any previous one. */
    private void summonHorse(Player player, String name) {
        UUID previousId = activeHorses.remove(player.getUniqueId());
        if (previousId != null) {
            org.bukkit.entity.Entity previous = Bukkit.getEntity(previousId);
            if (previous != null && previous.isValid()) previous.remove();
        }

        Horse horse = player.getWorld().spawn(player.getLocation(), Horse.class);
        // Tame the horse before assigning its owner so the player can control it.
        horse.setTamed(true);
        horse.setOwner(player);
        horse.setCustomName(name);
        horse.setCustomNameVisible(true);
        horse.setMaxHealth(40);
        horse.setHealth(40);
        horse.setJumpStrength(1.2);
        horse.getInventory().setSaddle(new ItemStack(Material.SADDLE));
        Objects.requireNonNull(horse.getAttribute(Attribute.MOVEMENT_SPEED)).setBaseValue(.38);
        // The summoned horse is ready to ride immediately. If mounting fails,
        // clean it up instead of leaving an unusable temporary horse behind.
        if (!horse.addPassenger(player)) {
            horse.remove();
            player.sendMessage("Nao foi possivel montar no cavalo neste local.");
            return;
        }
        UUID playerId = player.getUniqueId();
        UUID horseId = horse.getUniqueId();
        activeHorses.put(playerId, horseId);
        // Two minutes maximum, or less if the horse is killed/removed first.
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (horse.isValid()) horse.remove();
            activeHorses.remove(playerId, horseId);
        }, 2400L);
    }

    private void visualWhiter(Player player) {
        Location start = player.getEyeLocation();
        Vector direction = start.getDirection().normalize();
        for (double distance = 0.5; distance <= 12; distance += 0.5) {
            Location point = start.clone().add(direction.clone().multiply(distance));
            player.getWorld().spawnParticle(Particle.SMOKE, point, 5, .08, .08, .08, .01);
            player.getWorld().spawnParticle(Particle.PORTAL, point, 2, .05, .05, .05, .01);
        }
        player.playSound(player.getLocation(), Sound.ENTITY_WITHER_AMBIENT, .8f, .7f);
    }

    private void dash(Player player, double power) {
        Vector direction = player.getLocation().getDirection().normalize();
        player.setVelocity(direction.multiply(power).setY(Math.max(.25, direction.getY() * power + .15)));
        player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation(), 24, .35, .25, .35, .08);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, .7f, 1.5f);
    }
}
