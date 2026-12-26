package com.example.sculkcrossbow;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class SculkCrossbowListener implements Listener, CommandExecutor {
    private static final long SONIC_COOLDOWN_MS = 35_000L;

    private final JavaPlugin plugin;
    private final NamespacedKey sculkCrossbowKey;
    private final NamespacedKey sculkArrowKey;
    private final Map<UUID, Long> sonicCooldowns = new HashMap<>();

    public SculkCrossbowListener(JavaPlugin plugin) {
        this.plugin = plugin;
        this.sculkCrossbowKey = new NamespacedKey(plugin, "sculkified_crossbow");
        this.sculkArrowKey = new NamespacedKey(plugin, "sculkified_arrow");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can run this command.");
            return true;
        }
        player.getInventory().addItem(createSculkifiedCrossbow());
        player.sendMessage(Component.text("Received Sculkified Crossbow!", NamedTextColor.DARK_AQUA));
        return true;
    }

    private ItemStack createSculkifiedCrossbow() {
        ItemStack item = new ItemStack(Material.CROSSBOW);
        CrossbowMeta meta = (CrossbowMeta) item.getItemMeta();
        meta.displayName(Component.text("Sculkified Crossbow")
                .color(NamedTextColor.DARK_AQUA)
                .decoration(TextDecoration.ITALIC, false));
        meta.setChargedProjectiles(List.of(new ItemStack(Material.ARROW)));
        meta.getPersistentDataContainer().set(sculkCrossbowKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private boolean isSculkifiedCrossbow(ItemStack item) {
        if (item == null || item.getType() != Material.CROSSBOW || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(sculkCrossbowKey, PersistentDataType.BYTE);
    }

    private Location getCrossbowMuzzle(Player player) {
        Location eye = player.getEyeLocation();
        Vector forward = eye.getDirection().normalize();
        Vector right = forward.clone().crossProduct(new Vector(0, 1, 0));
        if (right.lengthSquared() < 0.0001) {
            right = new Vector(1, 0, 0);
        } else {
            right.normalize();
        }
        return eye.clone()
                .add(forward.multiply(0.85))
                .add(right.multiply(0.32))
                .subtract(0, 0.22, 0);
    }

    @EventHandler
    public void onSonicTrigger(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (event.getAction() != Action.LEFT_CLICK_AIR && event.getAction() != Action.LEFT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.isSneaking() || !isSculkifiedCrossbow(player.getInventory().getItemInMainHand())) {
            return;
        }
        event.setCancelled(true);
        triggerSonicBoom(player);
    }

    private void triggerSonicBoom(Player player) {
        long now = System.currentTimeMillis();
        long readyAt = sonicCooldowns.getOrDefault(player.getUniqueId(), 0L);
        if (now < readyAt) {
            long secsLeft = (readyAt - now + 999L) / 1000L;
            player.sendActionBar(Component.text("Sonic Boom recharging: " + secsLeft + "s", NamedTextColor.DARK_AQUA));
            return;
        }

        sonicCooldowns.put(player.getUniqueId(), now + SONIC_COOLDOWN_MS);
        World w = player.getWorld();
        Location muzzle = getCrossbowMuzzle(player);
        w.playSound(muzzle, Sound.ENTITY_WARDEN_SONIC_CHARGE, 2.0F, 1.0F);
        w.spawnParticle(Particle.SCULK_CHARGE_POP, muzzle, 18, 0.2, 0.2, 0.2, 0.04);

        new BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline() || player.isDead()) {
                    return;
                }
                World world = player.getWorld();
                Location origin = getCrossbowMuzzle(player);
                Vector dir = player.getEyeLocation().getDirection().normalize();
                world.playSound(origin, Sound.ENTITY_WARDEN_SONIC_BOOM, 3.0F, 1.0F);

                Set<UUID> hit = new HashSet<>();
                for (double dist = 0.75; dist <= 22.0; dist += 1.0) {
                    Location point = origin.clone().add(dir.clone().multiply(dist));
                    world.spawnParticle(Particle.SONIC_BOOM, point, 1, 0, 0, 0, 0);

                    for (Entity nearby : world.getNearbyEntities(point, 1.35, 1.35, 1.35)) {
                        if (!(nearby instanceof LivingEntity target)
                                || target.getUniqueId().equals(player.getUniqueId())
                                || !hit.add(target.getUniqueId())) {
                            continue;
                        }
                        target.damage(28.0, player);
                        Vector launch = dir.clone().multiply(3.2).setY(1.0);
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (target.isValid() && !target.isDead()) {
                                target.setVelocity(launch);
                            }
                        });
                    }
                }
            }
        }.runTaskLater(plugin, 20L);
    }

    @EventHandler
    public void onCrossbowShoot(EntityShootBowEvent event) {
        if (!isSculkifiedCrossbow(event.getBow())) {
            return;
        }
        Entity projectile = event.getProjectile();
        projectile.getPersistentDataContainer().set(sculkArrowKey, PersistentDataType.BYTE, (byte) 1);
        projectile.setVelocity(projectile.getVelocity().multiply(1.6));

        new BukkitRunnable() {
            @Override
            public void run() {
                if (!projectile.isValid() || projectile.isDead() || projectile.isOnGround()) {
                    cancel();
                    return;
                }
                Location loc = projectile.getLocation();
                loc.getWorld().spawnParticle(Particle.SONIC_BOOM, loc, 1, 0, 0, 0, 0);
            }
        }.runTaskTimer(plugin, 0L, 1L);

        if (event.getEntity() instanceof Player player) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                ItemStack mainHand = player.getInventory().getItemInMainHand();
                ItemStack offHand = player.getInventory().getItemInOffHand();
                ItemStack target = isSculkifiedCrossbow(mainHand) ? mainHand
                        : (isSculkifiedCrossbow(offHand) ? offHand : null);

                if (target != null && target.getItemMeta() instanceof CrossbowMeta meta && !meta.hasChargedProjectiles()) {
                    meta.setChargedProjectiles(List.of(new ItemStack(Material.ARROW)));
                    target.setItemMeta(meta);
                }
            });
        }
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow)) {
            return;
        }
        if (!arrow.getPersistentDataContainer().has(sculkArrowKey, PersistentDataType.BYTE)) {
            return;
        }
        if (event.getHitEntity() instanceof ExplosiveMinecart cart) {
            event.setCancelled(true);
            Location explosionLoc = cart.getLocation();
            Entity shooter = arrow.getShooter() instanceof Entity entity ? entity : null;
            cart.remove();
            arrow.remove();
            explosionLoc.getWorld().createExplosion(explosionLoc, 11.5f, false, true, shooter);
        }
    }
}
