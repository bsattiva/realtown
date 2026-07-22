from pathlib import Path
import math

import bpy
from mathutils import Vector

ROOT = Path(r"C:\Users\Maxim.Karpov\projects\real-world\newest-real")
OUT = ROOT / "docs" / "kitchen-view-concept.png"

bpy.ops.object.select_all(action="SELECT")
bpy.ops.object.delete()


def mat(name, color, roughness=0.7):
    material = bpy.data.materials.new(name)
    material.diffuse_color = color
    material.use_nodes = True
    bsdf = material.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Base Color"].default_value = color
    bsdf.inputs["Roughness"].default_value = roughness
    return material


plaster = mat("warm plaster", (0.82, 0.80, 0.72, 1), 0.85)
plaster_light = mat("light plaster", (0.9, 0.88, 0.8, 1), 0.85)
floor_mat = mat("timber floor", (0.62, 0.42, 0.25, 1), 0.65)
shadow_mat = mat("corridor shadow", (0.42, 0.40, 0.36, 1), 0.9)
trim_mat = mat("painted trim", (0.96, 0.94, 0.86, 1), 0.55)


def cube(name, loc, scale, material):
    bpy.ops.mesh.primitive_cube_add(size=1, location=loc)
    obj = bpy.context.object
    obj.name = name
    obj.dimensions = scale
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    obj.data.materials.append(material)
    return obj


# Kitchen shell.
cube("kitchen floor", (0, 0, -0.04), (9.0, 8.0, 0.08), floor_mat)
cube("kitchen ceiling", (0, 0, 3.05), (9.0, 8.0, 0.12), plaster)
cube("left kitchen wall", (-4.5, 0, 1.5), (0.12, 8.0, 3.0), plaster)
cube("right kitchen return", (4.5, 0, 1.5), (0.12, 8.0, 3.0), plaster)

# Cross wall with one doorway moved to the corridor gap.
cube("cross wall left of doorway", (-2.65, -3.0, 1.5), (3.7, 0.18, 3.0), plaster)
cube("cross wall right of doorway", (2.75, -3.0, 1.5), (3.5, 0.18, 3.0), plaster)
cube("door head", (0.0, -3.0, 2.55), (1.8, 0.18, 0.9), plaster)

# Door reveals.
cube("left reveal", (-0.95, -2.88, 1.25), (0.12, 0.18, 2.5), trim_mat)
cube("right reveal", (0.95, -2.88, 1.25), (0.12, 0.18, 2.5), trim_mat)
cube("top reveal", (0, -2.88, 2.48), (2.02, 0.18, 0.12), trim_mat)

# Corridor beyond the opening.
cube("corridor floor", (0, -5.1, -0.035), (2.15, 4.2, 0.07), floor_mat)
cube("corridor back wall", (0, -7.2, 1.5), (2.15, 0.16, 3.0), shadow_mat)
cube("corridor left wall", (-1.08, -5.1, 1.5), (0.14, 4.2, 3.0), plaster_light)
cube("corridor right stair screen wall", (1.08, -5.1, 1.5), (0.22, 4.2, 3.0), plaster)

# Extra stair-side blocking return, so no treads are visible from kitchen.
cube("stair hidden return face", (1.85, -4.3, 1.5), (1.1, 0.22, 3.0), plaster)
cube("right side shadow behind screen", (2.45, -5.3, 1.5), (0.5, 3.0, 3.0), shadow_mat)

# Simple skirting.
cube("front skirting left", (-2.65, -2.86, 0.12), (3.7, 0.08, 0.16), trim_mat)
cube("front skirting right", (2.75, -2.86, 0.12), (3.5, 0.08, 0.16), trim_mat)
cube("corridor left skirting", (-0.98, -5.1, 0.12), (0.08, 4.1, 0.16), trim_mat)
cube("corridor right skirting", (0.98, -5.1, 0.12), (0.08, 4.1, 0.16), trim_mat)

# Add warm light from kitchen and a softer fill in corridor.
bpy.ops.object.light_add(type="AREA", location=(0, 1.5, 2.7))
light = bpy.context.object
light.name = "kitchen softbox"
light.data.energy = 600
light.data.size = 5

bpy.ops.object.light_add(type="POINT", location=(0, -5.7, 2.2))
corridor_light = bpy.context.object
corridor_light.name = "corridor dim light"
corridor_light.data.energy = 90
corrridor_shadow = getattr(corridor_light.data, "shadow_soft_size", None)
if corrridor_shadow is not None:
    corridor_light.data.shadow_soft_size = 4


def look_at(obj, target):
    direction = Vector(target) - obj.location
    obj.rotation_euler = direction.to_track_quat("-Z", "Y").to_euler()


bpy.ops.object.camera_add(location=(0, 2.2, 1.55))
camera = bpy.context.object
camera.name = "Kitchen view camera"
look_at(camera, (0.15, -4.0, 1.35))
camera.data.lens = 24
camera.data.angle = math.radians(58)
bpy.context.scene.camera = camera

bpy.context.scene.render.engine = "BLENDER_EEVEE_NEXT"
bpy.context.scene.eevee.taa_render_samples = 64
bpy.context.scene.render.resolution_x = 1200
bpy.context.scene.render.resolution_y = 850
bpy.context.scene.view_settings.view_transform = "Filmic"
bpy.context.scene.view_settings.look = "Medium High Contrast"
bpy.context.scene.render.filepath = str(OUT)

bpy.ops.wm.save_as_mainfile(filepath=str(ROOT / "docs" / "kitchen-view-concept.blend"))
bpy.ops.render.render(write_still=True)
print(f"Rendered {OUT}")
