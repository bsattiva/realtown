import bpy
from pathlib import Path

ROOT = Path(r"C:\Users\Maxim.Karpov\projects\real-world\newest-real")
SOURCE = ROOT / "blender" / "semidetached_back_windows.glb"
TARGET = ROOT / "real" / "public" / "models" / "semidetached_street_house_v2.glb"

bpy.ops.object.select_all(action="SELECT")
bpy.ops.object.delete()

bpy.ops.import_scene.gltf(filepath=str(SOURCE))

removed = []

for obj in list(bpy.context.scene.objects):
    if obj.type != "MESH":
        continue

    name = obj.name.lower()
    material_names = " ".join(slot.material.name.lower() for slot in obj.material_slots if slot.material)
    dimensions = obj.dimensions

    is_exported_ground = name in {"ground", "plane"} or name.startswith("ground.")
    is_ground_slab = dimensions.x > 8 and dimensions.y > 8 and dimensions.z < 0.35
    is_pavement = "pavement" in name or "pavement" in material_names

    is_ground = is_exported_ground or is_pavement or is_ground_slab

    if is_ground:
        removed.append(obj.name)
        bpy.data.objects.remove(obj, do_unlink=True)

bpy.ops.export_scene.gltf(
    filepath=str(TARGET),
    export_format="GLB",
    export_apply=True,
)

print("Removed:", ", ".join(removed) if removed else "none")
print("Saved:", TARGET)
