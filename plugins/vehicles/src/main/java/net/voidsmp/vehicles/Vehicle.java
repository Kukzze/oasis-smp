package net.voidsmp.vehicles;

import io.papermc.paper.entity.TeleportFlag;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A vehicle that is being driven (or is settling to the ground after its driver left). Parked vehicles have no
 * Vehicle object and cost nothing per tick. Position is the ground point under the driver's seat.
 *
 * <p>Riders never sit on an entity that gets teleported: a teleport moves every passenger with a player position
 * packet and turns them by the vehicle's yaw change, which spins the camera and floods the anticheat. Instead each
 * seat is an invisible armor stand ({@link #carrier} for the driver) that is moved with velocity, and the model rides
 * the driver's carrier so it stays in step with the driver on the client.
 */
final class Vehicle {
    /** Share of the full turn rate a stopped ground vehicle still has. */
    private static final double MIN_TURN_FACTOR = 0.3;
    /** Farther than this (blocks) from its target, a seat stand is teleported instead of moved. */
    private static final double MAX_STEER = 3.5;

    final Interaction root;
    final ItemDisplay model;
    final VehicleType type;
    final ArmorStand carrier;
    final Map<Integer, ArmorStand> seats = new HashMap<>();
    double x;
    double y;
    double z;
    float yaw;
    float pitch;
    float roll;
    double speed;
    double strafe;
    double vy;
    boolean onGround;
    boolean moving;
    int ticks;
    private float sentYaw = Float.NaN;
    private float sentPitch;
    private float sentRoll;

    Vehicle(Interaction root, ItemDisplay model, VehicleType type, ArmorStand carrier) {
        this.root = root;
        this.model = model;
        this.type = type;
        this.carrier = carrier;
        Location l = root.getLocation();
        x = l.getX();
        y = l.getY();
        z = l.getZ();
        yaw = l.getYaw();
        onGround = blocked(root.getWorld(), x, y - 0.06, z, yaw);
    }

    Player driver() {
        if (carrier == null || !carrier.isValid()) return null;
        for (Entity e : carrier.getPassengers()) if (e instanceof Player p) return p;
        return null;
    }

    boolean hasRiders() {
        if (driver() != null) return true;
        for (ArmorStand s : seats.values()) if (s.isValid() && !s.getPassengers().isEmpty()) return true;
        return false;
    }

    /** Every player in the vehicle, driver first. */
    List<Player> riders() {
        List<Player> out = new ArrayList<>();
        Player d = driver();
        if (d != null) out.add(d);
        for (ArmorStand s : seats.values()) {
            if (!s.isValid()) continue;
            for (Entity e : s.getPassengers()) if (e instanceof Player p) out.add(p);
        }
        return out;
    }

    // ------------------------------------------------------------------ one physics tick
    /** Returns crash damage taken this tick (0 when none). */
    double tick(Player driver, double speedMultiplier) {
        ticks++;
        World w = root.getWorld();
        VehicleType t = type;
        Input in = driver != null ? driver.getCurrentInput() : null;
        boolean fwd = in != null && in.isForward();
        boolean back = in != null && in.isBackward();
        boolean left = in != null && in.isLeft();
        boolean right = in != null && in.isRight();
        boolean jump = in != null && in.isJump();
        boolean sneak = in != null && in.isSneak();
        boolean sprint = in != null && in.isSprint();
        double max = t.speed * speedMultiplier * (sprint && t.boost > 1 ? t.boost : 1);
        double f = (fwd ? 1 : 0) - (back ? 1 : 0);
        boolean inLiquid = liquid(w, x, y + 0.35, z);
        boolean onLiquid = !inLiquid && liquid(w, x, y - 0.12, z);
        float lookYaw = driver != null ? driver.getLocation().getYaw() : yaw;
        float lookPitch = driver != null ? driver.getLocation().getPitch() : 0;
        float delta = wrap(lookYaw - yaw);
        double crash = 0;
        double horizontal;
        float targetPitch = 0;
        float targetRoll = 0;

        switch (t.mode) {
            case GROUND, BOAT, HOVER -> {
                boolean grounded = onGround || (t.floats && (inLiquid || onLiquid));
                if (driver == null) f = 0;
                if (grounded) {
                    if (f > 0) speed = Math.min(max, speed + t.accel * (speed < 0 ? 2.5 : 1));
                    else if (f < 0) speed = Math.max(-max * 0.4, speed - t.accel * (speed > 0 ? 2.5 : 1));
                    else speed *= 0.94;
                } else speed *= 0.995;
                if (speed > max) speed = Math.max(max, speed - t.accel * 2);
                if (Math.abs(speed) < 0.003 && f == 0) speed = 0;
                if (t.mode == VehicleType.Mode.BOAT && !(inLiquid || onLiquid)) speed = clamp(speed, -0.05, 0.05);
                if (!t.floats && inLiquid) speed *= 0.9;
                // Steering follows the driver's view. Vehicles that cannot spin on the spot still turn slowly when
                // stopped, so they always end up facing where the driver looks.
                double rate = t.turn * (t.spin ? 1 : Math.max(MIN_TURN_FACTOR, Math.min(1, Math.abs(speed) / (0.25 * t.speed))));
                float turn = (float) clamp(delta, -rate, rate);
                yaw = wrap(yaw + turn);
                if (t.lean) targetRoll = (float) clamp(turn * 5 * Math.abs(speed) / t.speed, -25, 25);
                if (t.floats && inLiquid) vy = Math.min(vy + 0.06, 0.12);
                else if (t.floats && onLiquid) vy = 0;
                else {
                    vy = Math.max(vy - 0.08, -1.6);
                    if (inLiquid) vy = Math.max(vy, -0.12);
                }
                horizontal = speed;
                strafe = 0;
            }
            case FLY -> {
                double sd = (right ? 1 : 0) - (left ? 1 : 0);
                if (driver != null) {
                    if (f > 0) speed = Math.min(max, speed + t.accel);
                    else if (f < 0) speed = Math.max(-max * 0.5, speed - t.accel);
                    else speed *= 0.92;
                    strafe = approach(strafe, sd * max * 0.6, t.accel);
                    if (jump) vy = Math.min(vy + 0.06, t.climb);
                    else if (sneak) vy = Math.max(vy - 0.06, -t.climb);
                    else vy *= 0.8;
                    float turn = (float) clamp(delta, -t.turn, t.turn);
                    yaw = wrap(yaw + turn);
                    targetPitch = (float) (10 * speed / t.speed);
                    targetRoll = (float) clamp(strafe / Math.max(0.01, t.speed) * 14 + turn * 2, -20, 20);
                } else {
                    speed *= 0.9;
                    strafe *= 0.9;
                    vy = Math.max(vy - 0.06, -0.8);
                }
                if (Math.abs(speed) < 0.003 && f == 0) speed = 0;
                horizontal = speed;
            }
            default -> { // PLANE
                if (driver != null) {
                    if (f > 0) speed = Math.min(max, speed + t.accel);
                    else if (f < 0) speed = Math.max(0, speed - t.accel * 1.5);
                    else if (onGround) speed *= 0.97;
                } else speed *= onGround ? 0.9 : 0.99;
                boolean flying = !onGround || (speed >= t.takeoff && lookPitch < -8);
                if (!flying) {
                    double rate = t.turn * Math.min(1, speed / (0.2 * t.speed));
                    float turn = (float) clamp(delta, -rate, rate);
                    yaw = wrap(yaw + turn);
                    targetPitch = 0;
                    vy = Math.max(vy - 0.08, -1.6);
                    horizontal = speed;
                    if (t.floats && (inLiquid || onLiquid)) vy = inLiquid ? 0.08 : 0;
                } else {
                    float turn = (float) clamp(delta, -t.turn, t.turn);
                    yaw = wrap(yaw + turn);
                    targetRoll = (float) clamp(turn * 9, -40, 40);
                    float want = (float) clamp(driver != null ? lookPitch : 15, -40, 50);
                    double sink = 0;
                    if (speed < t.stall) {
                        want = Math.max(want, 20);
                        sink = -0.05 - (t.stall - speed) * 0.6;
                    }
                    pitch = approach(pitch, want, 2.5f);
                    double rad = Math.toRadians(pitch);
                    if (pitch > 0) speed = Math.min(max * 1.15, speed + Math.sin(rad) * 0.02);
                    else speed = Math.max(0, speed + Math.sin(rad) * 0.012);
                    horizontal = Math.cos(rad) * speed;
                    vy = -Math.sin(rad) * speed + sink;
                    targetPitch = Float.NaN;
                }
            }
        }
        if (!Float.isNaN(targetPitch)) pitch = approach(pitch, targetPitch, 2f);
        roll = approach(roll, targetRoll, 3f);

        // horizontal movement with step-up and wall sliding
        double yr = Math.toRadians(yaw);
        double fx = -Math.sin(yr);
        double fz = Math.cos(yr);
        double dx = fx * horizontal - Math.cos(yr) * strafe;
        double dz = fz * horizontal - Math.sin(yr) * strafe;
        if (Math.abs(dx) + Math.abs(dz) > 1e-4) {
            if (!w.isChunkLoaded(floor(x + dx * 4) >> 4, floor(z + dz * 4) >> 4)) {
                speed *= 0.5;
            } else if (!blocked(w, x + dx, y + 0.05, z + dz, yaw)) {
                x += dx;
                z += dz;
            } else if (!stepUp(w, dx, dz)) {
                if (!blocked(w, x + dx, y + 0.05, z, yaw)) x += dx;
                else if (!blocked(w, x, y + 0.05, z + dz, yaw)) z += dz;
                else {
                    if (Math.abs(horizontal) > 0.45) crash = Math.abs(horizontal) * 12;
                    speed *= -0.25;
                    strafe = 0;
                }
            }
        }
        // vertical movement
        double maxY = w.getMaxHeight() - 3;
        if (y + vy > maxY) vy = Math.min(0, maxY - y);
        if (onGround && vy <= 0 && blocked(w, x, y - 0.03, z, yaw)) {
            vy = 0;
        } else if (vy < 0) {
            if (!blocked(w, x, y + vy, z, yaw)) {
                y += vy;
                onGround = false;
            } else {
                double lo = vy;
                double hi = 0;
                for (int i = 0; i < 6; i++) {
                    double mid = (lo + hi) / 2;
                    if (blocked(w, x, y + mid, z, yaw)) lo = mid;
                    else hi = mid;
                }
                y += hi;
                if (vy < -0.75) crash = Math.max(crash, (-vy - 0.6) * 20);
                if (t.mode == VehicleType.Mode.PLANE && pitch > 25 && speed > 0.5) crash = Math.max(crash, speed * 20);
                vy = 0;
                onGround = true;
                if (t.mode == VehicleType.Mode.PLANE) pitch = Math.min(pitch, 0);
            }
        } else if (vy > 0) {
            if (!blocked(w, x, y + vy, z, yaw)) {
                y += vy;
                onGround = false;
            } else vy = 0;
        } else {
            onGround = blocked(w, x, y - 0.06, z, yaw);
        }
        return crash;
    }

    private boolean stepUp(World w, double dx, double dz) {
        if (!onGround || type.flies() && type.mode == VehicleType.Mode.FLY) return false;
        for (double s : new double[] {0.55, 1.05, type.step}) {
            if (s > type.step + 1e-6) break;
            if (!blocked(w, x + dx, y + s + 0.05, z + dz, yaw) && !blocked(w, x, y + s + 0.05, z, yaw)) {
                x += dx;
                z += dz;
                y += s;
                vy = 0;
                return true;
            }
        }
        return false;
    }

    /** Whether the vehicle body would collide with blocks (or hard entities, or the world border) at this spot. */
    boolean blocked(World w, double px, double py, double pz, float yawDeg) {
        VehicleType t = type;
        double yr = Math.toRadians(yawDeg);
        double fx = -Math.sin(yr);
        double fz = Math.cos(yr);
        double rx = -Math.cos(yr);
        double rz = -Math.sin(yr);
        double bx = px + rx * t.colX - fx * t.colZ;
        double bz = pz + rz * t.colX - fz * t.colZ;
        double r = t.colHalfWidth;
        double half = Math.max(0, t.colHalfLength - r);
        if (half < 0.05) return w.hasCollisionsIn(new BoundingBox(bx - r, py, bz - r, bx + r, py + t.colHeight, bz + r));
        int n = half > r * 1.6 ? 3 : 2;
        for (int i = 0; i < n; i++) {
            double k = n == 2 ? (i == 0 ? -1 : 1) : i - 1;
            double cx = bx + fx * half * k;
            double cz = bz + fz * half * k;
            if (w.hasCollisionsIn(new BoundingBox(cx - r, py, cz - r, cx + r, py + t.colHeight, cz + r))) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ syncing entities
    Quaternionf orientation() {
        return new Quaternionf().rotateY((float) Math.toRadians(-yaw)).rotateX((float) Math.toRadians(pitch)).rotateZ((float) Math.toRadians(roll));
    }

    // Riders must stay mounted through these teleports.
    @SuppressWarnings("removal")
    void sync(float yawOffset) {
        // The root only carries players while parked, so teleporting it here never touches a rider.
        Location cur = root.getLocation();
        if (Math.abs(cur.getX() - x) > 1e-4 || Math.abs(cur.getY() - y) > 1e-4 || Math.abs(cur.getZ() - z) > 1e-4 || Math.abs(cur.getYaw() - yaw) > 0.01) {
            root.teleport(new Location(root.getWorld(), x, y, z, yaw, 0), TeleportFlag.EntityState.RETAIN_PASSENGERS);
        }
        Quaternionf q = orientation();
        if (carrier != null && carrier.isValid()) steer(carrier, x, y + type.attach, z);
        if (!seats.isEmpty()) {
            for (Map.Entry<Integer, ArmorStand> e : seats.entrySet()) {
                ArmorStand s = e.getValue();
                if (!s.isValid()) continue;
                double[] st = type.seats.get(e.getKey());
                Vector3f off = q.transform(new Vector3f((float) -st[0], 0, (float) -st[2]));
                steer(s, x + off.x, y + off.y + st[1], z + off.z);
            }
        }
        if (Float.isNaN(sentYaw) || Math.abs(wrap(yaw - sentYaw)) > 0.4 || Math.abs(pitch - sentPitch) > 0.4 || Math.abs(roll - sentRoll) > 0.4) {
            applyTransform(model, type, q, yawOffset, 3);
            sentYaw = yaw;
            sentPitch = pitch;
            sentRoll = roll;
        }
    }

    static void applyTransform(ItemDisplay model, VehicleType t, Quaternionf q, float yawOffset, int duration) {
        Vector3f translation = q.transform(new Vector3f((float) -t.center[0], (float) t.center[1], (float) -t.center[2]));
        Quaternionf left = new Quaternionf(q).rotateY((float) Math.toRadians(yawOffset));
        model.setInterpolationDelay(0);
        model.setInterpolationDuration(duration);
        model.setTransformation(new Transformation(translation, left, new Vector3f(t.scale, t.scale, t.scale), new Quaternionf()));
    }

    /**
     * Moves a seat stand so its passenger attachment point (the top of its box) reaches the given point by the end of
     * this tick. Velocity moves are sent to clients as normal entity movement, so riders keep their own camera. Only a
     * stand that got stuck far away is teleported, and with its own unchanged yaw so riders are not turned.
     */
    // Riders must stay mounted through these teleports.
    @SuppressWarnings("removal")
    static void steer(ArmorStand s, double tx, double topY, double tz) {
        Location c = s.getLocation();
        double ty = topY - s.getHeight();
        double dx = tx - c.getX();
        double dy = ty - c.getY();
        double dz = tz - c.getZ();
        double d2 = dx * dx + dy * dy + dz * dz;
        if (!Double.isFinite(d2)) return;
        if (d2 > MAX_STEER * MAX_STEER) {
            s.setVelocity(new Vector());
            s.teleport(new Location(c.getWorld(), tx, ty, tz, c.getYaw(), c.getPitch()), TeleportFlag.EntityState.RETAIN_PASSENGERS);
            return;
        }
        s.setVelocity(new Vector(dx, dy, dz));
    }

    // ------------------------------------------------------------------ helpers
    static boolean liquid(World w, double x, double y, double z) {
        int bx = floor(x);
        int bz = floor(z);
        if (!w.isChunkLoaded(bx >> 4, bz >> 4)) return false;
        Block b = w.getBlockAt(bx, floor(y), bz);
        if (b.isLiquid()) return true;
        return b.getBlockData() instanceof Waterlogged wl && wl.isWaterlogged();
    }

    static int floor(double v) {
        return (int) Math.floor(v);
    }

    static float wrap(float a) {
        a %= 360f;
        if (a >= 180f) a -= 360f;
        if (a < -180f) a += 360f;
        return a;
    }

    static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static float approach(float v, float target, float step) {
        return v < target ? Math.min(target, v + step) : Math.max(target, v - step);
    }

    static double approach(double v, double target, double step) {
        return v < target ? Math.min(target, v + step) : Math.max(target, v - step);
    }
}
