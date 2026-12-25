package com.soulscythe.entity;

import com.soulscythe.SoulScytheMod;
import com.soulscythe.item.ScytheItem;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class ScytheEntity extends Projectile {
    private static final float SPIN_DAMAGE = 6.0F; // 3 hearts
    private static final float THROW_BURN_SECONDS = 3.0F;
    private static final int OUTBOUND_TICKS = 14;
    private static final int MAX_TICKS = 60;
    private static final int WHOOSH_INTERVAL_TICKS = 6;
    private static final double THROW_SWEEP_XZ = 0.625D; // 0.75 + (0.625 * 2) = 2.0 blocks wide
    private static final double THROW_SWEEP_Y = 0.35D;   // 0.40 + (0.35 * 2) = 1.1 blocks tall
    private static final double PULL_FRACTION = 0.2D;    // 1/5 of distance back toward owner (capped)
    private static final double MAX_PULL_SPEED = 0.6D;

    private static final EntityDataAccessor<ItemStack> DATA_STACK =
            SynchedEntityData.defineId(ScytheEntity.class, EntityDataSerializers.ITEM_STACK);

    private final Set<UUID> hitEntities = new HashSet<>();
    private int returnSlot = 0;
    private boolean returning = false;

    public ScytheEntity(EntityType<? extends ScytheEntity> type, Level level) {
        super(type, level);
    }

    public ScytheEntity(Level level, LivingEntity owner, ItemStack stack, int returnSlot) {
        super(SoulScytheMod.SCYTHE_ENTITY, level);
        setOwner(owner);
        setPos(owner.getX(), owner.getEyeY() - 0.15D, owner.getZ());
        this.entityData.set(DATA_STACK, stack.copy());
        this.returnSlot = returnSlot;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_STACK, new ItemStack(SoulScytheMod.SCYTHE_ITEM));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        ItemStack stack = getRenderStack();
        if (!stack.isEmpty()) {
            output.store("ScytheStack", ItemStack.CODEC, stack);
        }
        output.putInt("ReturnSlot", this.returnSlot);
        output.putBoolean("Returning", this.returning);
        output.putInt("FlightTicks", this.tickCount);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        input.read("ScytheStack", ItemStack.CODEC)
                .ifPresent(stack -> this.entityData.set(DATA_STACK, stack));
        this.returnSlot = input.getIntOr("ReturnSlot", 0);
        this.returning = input.getBooleanOr("Returning", false);
        this.tickCount = input.getIntOr("FlightTicks", 0);
    }

    public ItemStack getRenderStack() {
        return this.entityData.get(DATA_STACK);
    }

    private void startReturning() {
        if (!returning) {
            returning = true;
        }
    }

    private void returnToInventory(Entity owner) {
        ItemStack stack = getRenderStack().copy();
        if (owner instanceof Player player) {
            boolean validSlot = (this.returnSlot >= 0 && this.returnSlot < 36) || this.returnSlot == 40;
            if (validSlot && player.getInventory().getItem(this.returnSlot).isEmpty()) {
                player.getInventory().setItem(this.returnSlot, stack);
            } else if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
            level().playSound(
                    null,
                    player.getX(),
                    player.getY(),
                    player.getZ(),
                    SoundEvents.ITEM_PICKUP,
                    SoundSource.PLAYERS,
                    0.6F,
                    1.2F
            );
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

        if (!level().isClientSide() && tickCount % WHOOSH_INTERVAL_TICKS == 1) {
            level().playSound(
                    null,
                    getX(),
                    getY(),
                    getZ(),
                    SoundEvents.PLAYER_ATTACK_SWEEP,
                    SoundSource.PLAYERS,
                    0.45F,
                    1.35F
            );
        }

        if (tickCount >= OUTBOUND_TICKS) {
            startReturning();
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
            startReturning();
        }

        if (level() instanceof ServerLevel serverLevel) {
            var sweepBox = getBoundingBox()
                    .expandTowards(getDeltaMovement())
                    .inflate(THROW_SWEEP_XZ, THROW_SWEEP_Y, THROW_SWEEP_XZ);
            for (Entity target : serverLevel.getEntities(this, sweepBox, this::canHitEntity)) {
                if (target != owner && hitEntities.add(target.getUUID())) {
                    target.hurtServer(serverLevel, damageSources().thrown(this, owner), SPIN_DAMAGE);
                    if (target instanceof LivingEntity living) {
                        living.igniteForSeconds(THROW_BURN_SECONDS);
                        if (living.isAlive()) {
                            if (owner != null) {
                                Vec3 toOwner = owner.position().subtract(living.position());
                                if (toOwner.lengthSqr() > 1.0E-4D) {
                                    Vec3 pull = toOwner.scale(PULL_FRACTION);
                                    if (pull.length() > MAX_PULL_SPEED) {
                                        pull = pull.normalize().scale(MAX_PULL_SPEED);
                                    }
                                    living.setDeltaMovement(living.getDeltaMovement().add(pull.x, Math.min(pull.y, 0.15D), pull.z));
                                    living.hurtMarked = true;
                                }
                            }
                            ScytheItem.applyUndeadStun(living);
                        } else {
                            serverLevel.sendParticles(
                                    ParticleTypes.LARGE_SMOKE,
                                    living.getX(),
                                    living.getY() + living.getBbHeight() * 0.5D,
                                    living.getZ(),
                                    10,
                                    0.25D,
                                    0.3D,
                                    0.25D,
                                    0.02D
                            );
                            if (owner instanceof LivingEntity livingOwner) {
                                ScytheItem.rewardKillHeal(livingOwner);
                            }
                        }
                    }
                }
            }
        }

        Vec3 motion = getDeltaMovement();
        setPos(getX() + motion.x, getY() + motion.y, getZ() + motion.z);

        if (level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.SOUL, getX(), getY(), getZ(), 1, 0.08D, 0.08D, 0.08D, 0.01D);
        }
    }
}
