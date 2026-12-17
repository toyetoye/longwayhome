# Vehicle art source

`build_vehicles.py` authors three original unbranded cars in Blender 4.3.2, writes
the mobile meshes under `assets/vehicles`, saves an editable Blender scene, and
renders the three-car stage for visual review.

```bash
blender --background --python art/build_vehicles.py
```

The models use a shaped body shell, cut wheel openings, sloped cabin glass,
separate pillars, bevelled panels, mirrors, handles, lamps, bumpers and independently
rotatable tyres/rims/spokes. The compact has a shorter body and hatch spoiler;
the SUV has a taller cabin, larger wheels, arch trim, roof rails and skid plates.

The source stage uses Cycles studio lighting. Its PNG shows the asset shape and
is not a claim about the mobile renderer's shading or frame rate. Final acceptance
must use the app's shared renderer and then a physical phone.

The export keeps glass opaque and uses diffuse/specular/emissive materials to
remain compatible with the current GLES2 shader path. A future glTF/PBR export
can reuse the authored geometry after that renderer integration is validated.

The `.blend` places the cars side by side for editing and review; regenerating
the runtime assets uses the script's specifications at the vehicle origin.
All artwork was created in this project; no external models, textures or fonts
were downloaded.
