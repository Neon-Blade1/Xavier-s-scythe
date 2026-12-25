package com.example;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.*;

public final class SoulScythePlugin extends JavaPlugin implements Listener {
    private NamespacedKey scytheKey, damageKey, speedKey, recipeKey, modelKey;
    private final Map<UUID, ItemDisplay> backDisplays = new HashMap<>();

    @Override
    public void onEnable() {
        scytheKey = new NamespacedKey(this, "xaviers_scythe");
        damageKey = new NamespacedKey(this, "attack_damage");
        speedKey = new NamespacedKey(this, "attack_speed");
        recipeKey = new NamespacedKey(this, "xaviers_scythe_recipe");
        modelKey = new NamespacedKey("soulscythe", "xaviers_scythe");
        ShapedRecipe r = new ShapedRecipe(recipeKey, createScythe()).shape("III", "RS/", "  /");
        r.setIngredient('I', Material.IRON_INGOT);
        r.setIngredient('R', Material.REDSTONE);
        r.setIngredient('S', Material.STRING);
        r.setIngredient('/', Material.STICK);
        Bukkit.addRecipe(r);
        Bukkit.getPluginManager().registerEvents(this, this);
        new BukkitRunnable() {
            @Override public void run() {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    tickBuffs(p);
                    syncBack(p);
                }
            }
        }.runTaskTimer(this, 1L, 1L);
    }

    @Override
    public void onDisable() {
        backDisplays.values().forEach(d -> { if (d.isValid()) d.remove(); });
        backDisplays.clear();
    }

    public ItemStack createScythe() {
        ItemStack s = new ItemStack(Material.IRON_HOE);
        ItemMeta m = s.getItemMeta();
        m.displayName(Component.text("Xavier's Scythe", NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false));
        m.lore(List.of(Component.text("Throw: 2.0-block sweep, pulls & burns, heals 1 heart on kill | Held: Regen, Resistance & Strength", NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false)));
        m.setMaxStackSize(1);
        m.setItemModel(modelKey);
        if (m instanceof Damageable d) d.setMaxDamage(2031);
        m.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(damageKey, 10.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        m.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(speedKey, -2.7, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        m.getPersistentDataContainer().set(scytheKey, PersistentDataType.BYTE, (byte) 1);
        s.setItemMeta(m);
        return s;
    }

    private boolean isScythe(ItemStack s) {
        return s != null && !s.getType().isAir() && s.hasItemMeta() && s.getItemMeta().getPersistentDataContainer().has(scytheKey, PersistentDataType.BYTE);
    }

    private void tickBuffs(Player p) {
        PlayerInventory inv = p.getInventory();
        if (!isScythe(inv.getItemInMainHand()) && !isScythe(inv.getItemInOffHand())) return;
        for (PotionEffectType t : List.of(PotionEffectType.REGENERATION, PotionEffectType.RESISTANCE, PotionEffectType.STRENGTH)) {
            PotionEffect cur = p.getPotionEffect(t);
            if (cur == null || cur.getDuration() <= 55) p.addPotionEffect(new PotionEffect(t, 100, 0, true, false, true));
        }
    }

    private void syncBack(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack found = null;
        if (!isScythe(inv.getItemInMainHand()) && !isScythe(inv.getItemInOffHand())) {
            for (int i = 0; i < 36; i++) if (isScythe(inv.getItem(i))) { found = inv.getItem(i); break; }
        }
        ItemDisplay d = backDisplays.get(p.getUniqueId());
        if (found == null || p.isDead()) {
            if (d != null) { d.remove(); backDisplays.remove(p.getUniqueId()); }
            return;
        }
        if (d == null || !d.isValid()) {
            ItemStack item = found.clone();
            d = p.getWorld().spawn(p.getLocation(), ItemDisplay.class, e -> {
                e.setItemStack(item);
                e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                e.setBillboard(Display.Billboard.FIXED);
                e.setPersistent(false);
                e.setTransformation(new Transformation(new Vector3f(-0.12F, -0.55F, -0.22F), new AxisAngle4f((float) Math.toRadians(-110.48), 1, 0, 0), new Vector3f(1.35F), new AxisAngle4f((float) Math.toRadians(179.97), 0, 0, 1)));
            });
            p.addPassenger(d);
            backDisplays.put(p.getUniqueId(), d);
        }
        d.setRotation(p.getBodyYaw(), 0F);
    }

    private void stunUndead(LivingEntity t) {
        if (!t.isDead() && Tag.ENTITY_TYPES_SENSITIVE_TO_SMITE.isTagged(t.getType())) {
            t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 30, 6, false, true, true));
            t.setVelocity(new Vector(0, t.getVelocity().getY(), 0));
        }
    }

    @EventHandler
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity t) || !isScythe(p.getInventory().getItemInMainHand())) return;
        if (p.getFallDistance() > 0 && !p.isOnGround() && !p.isClimbing() && !p.isInWater() && !p.isInsideVehicle() && !p.isSprinting()) e.setDamage(e.getDamage() + 1.5);
        Bukkit.getScheduler().runTask(this, () -> stunUndead(t));
    }

    @EventHandler
    public void onThrow(PlayerInteractEvent e) {
        if ((e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) || (e.getHand() != EquipmentSlot.HAND && e.getHand() != EquipmentSlot.OFF_HAND)) return;
        Player p = e.getPlayer();
        PlayerInventory inv = p.getInventory();
        boolean off = e.getHand() == EquipmentSlot.OFF_HAND;
        ItemStack held = off ? inv.getItemInOffHand() : inv.getItemInMainHand();
        if (!isScythe(held) || p.hasCooldown(held.getType())) return;
        e.setCancelled(true);
        int slot = off ? 40 : inv.getHeldItemSlot();
        ItemStack copy = held.clone();
        if (off) inv.setItemInOffHand(null); else inv.setItemInMainHand(null);
        if (copy.getItemMeta() instanceof Damageable dmg) {
            int next = dmg.getDamage() + 1;
            if (next >= (dmg.hasMaxDamage() ? dmg.getMaxDamage() : 2031)) return;
            dmg.setDamage(next);
            copy.setItemMeta(dmg);
        }
        p.setCooldown(copy.getType(), 100);
        World w = p.getWorld();
        Location start = p.getEyeLocation().subtract(0, 0.15, 0);
        Vector dir = start.getDirection().normalize().multiply(1.35);
        ItemDisplay proj = w.spawn(start, ItemDisplay.class, d -> {
            d.setItemStack(copy.clone());
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setBillboard(Display.Billboard.FIXED);
            d.setPersistent(false);
        });
        w.playSound(start, Sound.ITEM_TRIDENT_THROW, 0.9F, 0.9F);
        Set<UUID> hit = new HashSet<>();
        new BukkitRunnable() {
            int ticks = 0; boolean ret = false; Vector vel = dir.clone();
            @Override public void run() {
                ticks++;
                if (!proj.isValid() || !p.isOnline() || p.isDead()) { giveBack(p, proj.getLocation(), copy, slot); proj.remove(); cancel(); return; }
                Location cur = proj.getLocation();
                if (ticks >= 14 || cur.getBlock().getType().isSolid()) ret = true;
                if (ret) {
                    Vector to = p.getEyeLocation().toVector().subtract(cur.toVector());
                    if (to.length() <= 1.35 || ticks >= 60) { giveBack(p, cur, copy, slot); proj.remove(); cancel(); return; }
                    vel = to.normalize().multiply(1.15);
                }
                Location nxt = cur.clone().add(vel);
                proj.teleport(nxt);
                proj.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f((float) Math.toRadians(90), 1, 0, 0), new Vector3f(1.35F), new AxisAngle4f((float) Math.toRadians(ticks * 42F), 0, 0, 1)));
                w.spawnParticle(Particle.SOUL, nxt, 1, 0.05, 0.05, 0.05, 0);
                if (ticks % 6 == 1) w.playSound(nxt, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.45F, 1.35F);
                for (Entity n : w.getNearbyEntities(nxt, 1.0, 0.55, 1.0)) {
                    if (!(n instanceof LivingEntity t) || t.getUniqueId().equals(p.getUniqueId()) || !hit.add(t.getUniqueId())) continue;
                    t.damage(6.0, p);
                    t.setFireTicks(60);
                    if (t.isDead()) {
                        w.spawnParticle(Particle.LARGE_SMOKE, t.getLocation().add(0, 0.9, 0), 10, 0.25, 0.25, 0.25, 0.02);
                        if (!p.isDead()) p.setHealth(Math.min(p.getAttribute(Attribute.MAX_HEALTH).getValue(), p.getHealth() + 2.0));
                    } else {
                        Vector pull = p.getLocation().toVector().subtract(t.getLocation().toVector()).multiply(0.2);
                        if (pull.length() > 0.6) pull = pull.normalize().multiply(0.6);
                        pull.setY(Math.min(pull.getY(), 0.15));
                        t.setVelocity(pull);
                        stunUndead(t);
                    }
                }
            }
        }.runTaskTimer(this, 1L, 1L);
    }

    private void giveBack(Player p, Location loc, ItemStack s, int slot) {
        if (!p.isOnline() || p.isDead()) { loc.getWorld().dropItemNaturally(loc, s); return; }
        PlayerInventory inv = p.getInventory();
        ItemStack ex = slot == 40 ? inv.getItemInOffHand() : inv.getItem(slot);
        if (ex == null || ex.getType().isAir()) { if (slot == 40) inv.setItemInOffHand(s); else inv.setItem(slot, s); }
        else inv.addItem(s).values().forEach(i -> p.getWorld().dropItemNaturally(p.getLocation(), i));
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6F, 1.2F);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        ItemDisplay d = backDisplays.remove(e.getPlayer().getUniqueId());
        if (d != null && d.isValid()) d.remove();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String... args) {
        if (sender instanceof Player p && p.hasPermission("soulscythe.give")) { p.getInventory().addItem(createScythe()); return true; }
        return false;
    }
}
