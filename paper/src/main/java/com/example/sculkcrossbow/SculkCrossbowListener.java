package com.example.sculkcrossbow;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.List;

public class SculkCrossbowListener implements Listener, CommandExecutor {
    private final JavaPlugin plugin;
    private final NamespacedKey sculkCrossbowKey;
    private final NamespacedKey sculkArrowKey;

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
