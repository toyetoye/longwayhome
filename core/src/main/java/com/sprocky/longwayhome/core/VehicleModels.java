package com.sprocky.longwayhome.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute;
import com.badlogic.gdx.graphics.g3d.model.Node;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Blender-authored meshes with Java-managed backing buffers for wallpaper context recovery. */
final class VehicleModels implements Disposable {
    private static final String[] FILES = {"tourer", "compact", "trail"};
    private final Variant[] variants = new Variant[FILES.length];
    private final HashMap<Long, Car> cars = new HashMap<Long, Car>();
    private final Quaternion spinRotation = new Quaternion();

    private static final class Wheel {
        final String node;
        final boolean front;
        Wheel(String node, boolean front) { this.node = node; this.front = front; }
    }
    private static final class Variant {
        Model model;
        float radius;
        final Array<Wheel> wheels = new Array<Wheel>();
    }
    private static final class Car {
        final int style;
        final ModelInstance model;
        final Node[] wheels;
        final boolean[] front;
        boolean used;
        Car(int style, Variant variant) {
            this.style = style;
            model = new ModelInstance(variant.model);
            wheels = new Node[variant.wheels.size];
            front = new boolean[wheels.length];
            for (int i = 0; i < wheels.length; i++) {
                Wheel wheel = variant.wheels.get(i);
                wheels[i] = model.getNode(wheel.node, true);
                front[i] = wheel.front;
            }
        }
    }

    VehicleModels() {
        try {
            for (int i = 0; i < variants.length; i++) variants[i] = load(FILES[i]);
        } catch (RuntimeException error) {
            dispose();
            throw error;
        }
    }

    private static Color color(JsonValue value, Color fallback) {
        if (value == null) return new Color(fallback);
        float[] c = value.asFloatArray();
        return new Color(c[0], c[1], c[2], c.length > 3 ? c[3] : 1);
    }

    private Variant load(String name) {
        JsonValue data = new JsonReader().parse(Gdx.files.internal("vehicles/" + name + ".json"));
        if (data.getInt("version", 0) != 1) throw new IllegalArgumentException("Unsupported vehicle asset: " + name);
        Variant result = new Variant();
        result.radius = data.getFloat("wheelRadius", .48f);
        HashMap<String, Material> materials = new HashMap<String, Material>();
        for (JsonValue item = data.get("materials").child; item != null; item = item.next) {
            Material material = new Material(item.getString("id"));
            material.set(ColorAttribute.createDiffuse(color(item.get("diffuse"), Color.WHITE)));
            material.set(ColorAttribute.createSpecular(color(item.get("specular"), Color.DARK_GRAY)));
            material.set(FloatAttribute.createShininess(item.getFloat("shininess", 24)));
            if (item.has("emissive")) material.set(ColorAttribute.createEmissive(color(item.get("emissive"), Color.BLACK)));
            if ("paint".equals(material.id)) {
                material.set(new ScenicShaderProvider.SurfaceAttribute(ScenicShaderProvider.CAR_PAINT));
            } else if ("glass".equals(material.id) || "chrome".equals(material.id)) {
                material.set(new ScenicShaderProvider.SurfaceAttribute(ScenicShaderProvider.GLASS));
            }
            materials.put(material.id, material);
        }
        ModelBuilder builder = new ModelBuilder();
        builder.begin();
        Array<Mesh> allocatedMeshes = new Array<Mesh>();
        try {
            int n = 0;
            for (JsonValue part = data.get("parts").child; part != null; part = part.next) {
                if (part.has("door")) continue;
                float[] vertices = part.get("vertices").asFloatArray();
                int[] rawIndices = part.get("indices").asIntArray();
                if (vertices.length % 6 != 0 || vertices.length / 6 > 65535) throw new IllegalArgumentException("Invalid vehicle vertex count");
                short[] indices = new short[rawIndices.length];
                for (int i = 0; i < rawIndices.length; i++) {
                    if (rawIndices[i] < 0 || rawIndices[i] >= vertices.length / 6) throw new IllegalArgumentException("Invalid vehicle index");
                    indices[i] = (short)rawIndices[i];
                }
                Mesh mesh = new Mesh(Mesh.VertexDataType.VertexBufferObjectSubData, true,
                        vertices.length / 6, indices.length, VertexAttribute.Position(), VertexAttribute.Normal());
                allocatedMeshes.add(mesh);
                mesh.setVertices(vertices);
                mesh.setIndices(indices);
                Node node = builder.node();
                node.id = "part_" + n++;
                float[] pivot = part.get("pivot").asFloatArray();
                node.translation.set(pivot[0], pivot[1], pivot[2]);
                Material material = materials.get(part.getString("material"));
                if (material == null) throw new IllegalArgumentException("Unknown vehicle material");
                builder.part(node.id, mesh, GL20.GL_TRIANGLES, material);
                if (part.getBoolean("wheel", false)) result.wheels.add(new Wheel(node.id, part.getBoolean("front", false)));
            }
            result.model = builder.end();
            return result;
        } catch (RuntimeException | Error failure) {
            // The completed model normally owns these meshes. Before end()
            // succeeds, clean them up here while preserving the original error.
            for (Mesh mesh : allocatedMeshes) {
                try { mesh.dispose(); }
                catch (RuntimeException | Error cleanupFailure) {
                    if (cleanupFailure != failure) failure.addSuppressed(cleanupFailure);
                }
            }
            throw failure;
        }
    }

    void beginFrame() { for (Car car : cars.values()) car.used = false; }

    ModelInstance pose(long id, int style, float x, float z, float yaw, double distance,
                       float speed, float steering, boolean braking, float night, boolean hero) {
        style = Math.max(0, Math.min(variants.length - 1, style));
        Car car = cars.get(id);
        if (car == null || car.style != style) {
            car = new Car(style, variants[style]);
            cars.put(id, car);
        }
        car.used = true;
        float spin = (float)((distance / variants[style].radius * 180 / Math.PI) % 360);
        spinRotation.set(Vector3.X, spin);
        for (int i = 0; i < car.wheels.length; i++) {
            car.wheels[i].rotation.set(Vector3.Y, car.front[i] ? steering : 0).mul(spinRotation);
        }
        car.model.calculateTransforms();
        float bob = (float)Math.sin(distance * 2.7) * .012f * Math.min(speed / 8, 1);
        car.model.transform.setToTranslation(x, .13f + bob, z).rotate(Vector3.Y, yaw);
        Material lamp = car.model.getMaterial("headlight");
        if (lamp != null) {
            ColorAttribute emission = (ColorAttribute)lamp.get(ColorAttribute.Emissive);
            if (emission != null) emission.color.set(.22f + .72f * night, .19f + .62f * night, .13f + .40f * night, 1);
        }
        Material brake = car.model.getMaterial("brake");
        if (brake != null) {
            ColorAttribute emission = (ColorAttribute)brake.get(ColorAttribute.Emissive);
            if (emission != null) emission.color.set(braking ? .92f : .18f, braking ? .07f : .016f, .012f, 1);
        }
        return car.model;
    }

    void endFrame() {
        Iterator<Map.Entry<Long, Car>> iterator = cars.entrySet().iterator();
        while (iterator.hasNext()) if (!iterator.next().getValue().used) iterator.remove();
    }

    @Override public void dispose() {
        cars.clear();
        for (Variant variant : variants) if (variant != null && variant.model != null) variant.model.dispose();
    }
}
