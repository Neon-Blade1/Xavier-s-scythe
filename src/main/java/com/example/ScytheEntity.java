package com.example;

import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class ScytheEntity extends Projectile {
    private static final float SPIN_DAMAGE = 6.0F; // 3 hearts
    private static final int OUTBOUND_TICKS = 14;
    private static final int MAX_TICKS = 60;

    private final Set<UUID> hitEntities = new HashSet<>();
    private ItemStack renderStack = new ItemStack(SoulScytheMod.SCYTHE_ITEM);
    private int returnSlot = 0;
    private boolean returning = false;

    public ScytheEntity(EntityType<? extends ScytheEntity> type, Level level) {
        super(type, level);
    }

    public ScytheEntity(Level level, LivingEntity owner, ItemStack stack, int returnSlot) {
        super(SoulScytheMod.SCYTHE_ENTITY, level);
        setOwner(owner);
        setPos(owner.getX(), owner.getEyeY() - 0.15D, owner.getZ());
        this.renderStack = stack.copy();
        this.returnSlot = returnSlot;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    public ItemStack getRenderStack() {
        return renderStack;
    }

    private void returnToInventory(Entity owner) {
        if (owner instanceof Player player) {
            if (player.getInventory().getItem(returnSlot).isEmpty()) {
                player.getInventory().setItem(returnSlot, renderStack);
            } else if (!player.getInventory().add(renderStack)) {
                player.drop(renderStack, false);
            }
        }
        discard();
    }

    @Override
    public void tick() {
        super.tick();
        Entity owner = getOwner();

        if (!level().isClientSide() && (owner == null || !owner.isAlive() || tickCount > MAX_TICKS)) {
            if (owner != null) {
                returnToInventory(owner);
            } else {
                discard();
            }
            return;
        }

        if (tickCount >= OUTBOUND_TICKS) {
            returning = true;
        }

        if (returning && owner != null) {
            Vec3 back = owner.getEyePosition().subtract(position());
            if (!level().isClientSide() && back.length() < 1.35D) {
                returnToInventory(owner);
                return;
            }
            setDeltaMovement(back.normalize().scale(1.15D));
        }

        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() == HitResult.Type.BLOCK && !returning) {
            returning = true;
        } else if (hit instanceof EntityHitResult entityHit && level() instanceof ServerLevel serverLevel) {
            Entity target = entityHit.getEntity();
            if (target != owner && hitEntities.add(target.getUUID())) {
                target.hurtServer(serverLevel, damageSources().thrown(this, owner), SPIN_DAMAGE);
            }
        }

        Vec3 motion = getDeltaMovement();
        setPos(getX() + motion.x, getY() + motion.y, getZ() + motion.z);
    }
}
