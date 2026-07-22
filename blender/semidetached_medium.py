from pathlib import Path

import bpy

ROOT = Path(r"C:\Users\Maxim.Karpov\projects\real-world\newest-real")
BRICK_TEXTURE = ROOT / "Red-Stock_AdobeRGB-SQ.webp"
GLB_TARGET = ROOT / "blender" / "semidetached_medium.glb"
BLEND_TARGET = ROOT / "blender" / "semidetached_medium.blend"
PUBLIC_TARGET = ROOT / "real" / "public" / "models" / "semidetached_medium.glb"


bpy.ops.object.select_all(action="SELECT")
bpy.ops.object.delete()


def material(name, color, roughness=0.65):
    mat = bpy.data.materials.new(name)
    mat.diffuse_color = color
    mat.use_nodes = True
    bsdf = mat.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Base Color"].default_value = color
    bsdf.inputs["Roughness"].default_value = roughness
    return mat


def image_material(name, image_path, fallback_color, roughness=0.82):
    mat = material(name, fallback_color, roughness)
    if not image_path.exists():
        return mat

    nodes = mat.node_tree.nodes
    links = mat.node_tree.links
    bsdf = nodes["Principled BSDF"]
    image = bpy.data.images.load(str(image_path), check_existing=True)
    image.pack()
    tex = nodes.new("ShaderNodeTexImage")
    tex.image = image
    links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
    return mat


def cube(name, location, dimensions, mat=None):
    bpy.ops.mesh.primitive_cube_add(size=1, location=location)
    obj = bpy.context.object
    obj.name = name
    obj.dimensions = dimensions
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if mat:
        obj.data.materials.append(mat)
    return obj


def plane(name, vertices, mat, uv_repeat=(1, 1)):
    mesh = bpy.data.meshes.new(f"{name} Mesh")
    mesh.from_pydata(vertices, [], [(0, 1, 2, 3)])
    mesh.update()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    obj.data.materials.append(mat)
    uv_layer = mesh.uv_layers.new(name="UVMap")
    for loop, uv in zip(uv_layer.data, ((0, 0), (uv_repeat[0], 0), uv_repeat, (0, uv_repeat[1]))):
        loop.uv = uv
    return obj


brick_base_mat = material("Medium Brick Base Wall", (0.67, 0.34, 0.24, 1), roughness=0.82)
brick_mat = image_material("Medium Brick Texture", BRICK_TEXTURE, (0.67, 0.34, 0.24, 1), roughness=0.86)
roof_mat = material("Dark Slate Roof", (0.12, 0.13, 0.13, 1), roughness=0.72)
plinth_mat = material("Concrete Plinth", (0.55, 0.55, 0.51, 1), roughness=0.78)
door_mat = material("Dark Red Door", (0.42, 0.02, 0.015, 1), roughness=0.58)
trim_mat = material("Warm White Window Trim", (0.86, 0.84, 0.76, 1), roughness=0.54)
glass_mat = material("Muted Window Glass", (0.36, 0.42, 0.43, 1), roughness=0.38)
black_mat = material("Black Door Letter Plate", (0.02, 0.018, 0.014, 1), roughness=0.45)

BODY_WIDTH = 8.1
BODY_DEPTH = 5.05
BODY_HEIGHT = 5.0
FRONT_Y = -2.56
BACK_Y = 2.56

cube("Medium Semidetached Collision Body", (0, 0, BODY_HEIGHT / 2), (BODY_WIDTH, BODY_DEPTH, BODY_HEIGHT), brick_base_mat)
cube("Party Wall Seam", (0, FRONT_Y - 0.035, 2.55), (0.035, 0.04, 4.85), black_mat)
plane("Front Brick Facade", [(-4.06, FRONT_Y - 0.061, 0), (4.06, FRONT_Y - 0.061, 0), (4.06, FRONT_Y - 0.061, BODY_HEIGHT), (-4.06, FRONT_Y - 0.061, BODY_HEIGHT)], brick_mat, (5.8, 3.0))
plane("Back Brick Facade", [(4.06, BACK_Y + 0.061, 0), (-4.06, BACK_Y + 0.061, 0), (-4.06, BACK_Y + 0.061, BODY_HEIGHT), (4.06, BACK_Y + 0.061, BODY_HEIGHT)], brick_mat, (5.8, 3.0))

cube("Roof", (0, 0, 5.28), (8.35, 5.25, 0.46), roof_mat)
cube("Front Eaves", (0, FRONT_Y - 0.08, 5.02), (8.55, 0.18, 0.18), roof_mat)
cube("Back Eaves", (0, BACK_Y + 0.08, 5.02), (8.55, 0.18, 0.18), roof_mat)

cube("Front Plinth", (0, FRONT_Y - 0.06, 0.21), (8.12, 0.12, 0.42), plinth_mat)
cube("Back Plinth", (0, BACK_Y + 0.06, 0.21), (8.12, 0.12, 0.42), plinth_mat)
cube("Left Side Plinth", (-4.08, 0, 0.21), (0.12, 5.05, 0.42), plinth_mat)
cube("Right Side Plinth", (4.08, 0, 0.21), (0.12, 5.05, 0.42), plinth_mat)


def add_window(name, x, y, z, width=0.9, height=0.8):
    frame = 0.075
    depth = 0.06
    cube(f"{name} Glass", (x, y - 0.012 if y < 0 else y + 0.012, z), (width * 0.9, 0.035, height * 0.86), glass_mat)
    cube(f"{name} Left Frame", (x - width / 2 - frame / 2, y, z), (frame, depth, height + frame * 2), trim_mat)
    cube(f"{name} Right Frame", (x + width / 2 + frame / 2, y, z), (frame, depth, height + frame * 2), trim_mat)
    cube(f"{name} Top Frame", (x, y, z + height / 2 + frame / 2), (width + frame * 2, depth, frame), trim_mat)
    cube(f"{name} Bottom Frame", (x, y, z - height / 2 - frame / 2), (width + frame * 2, depth, frame), trim_mat)
    cube(f"{name} Meeting Rail", (x, y - 0.018 if y < 0 else y + 0.018, z), (width, depth, 0.045), trim_mat)
    for offset in (-width / 6, width / 6):
        cube(f"{name} Muntin {offset}", (x + offset, y - 0.022 if y < 0 else y + 0.022, z), (0.035, depth, height * 0.9), trim_mat)


def add_door(name, x):
    cube(f"{name} Door", (x, FRONT_Y - 0.055, 1.0), (0.8, 0.08, 2.0), door_mat)
    cube(f"{name} Top Rail", (x, FRONT_Y - 0.095, 1.72), (0.52, 0.035, 0.36), door_mat)
    cube(f"{name} Bottom Rail", (x, FRONT_Y - 0.095, 0.62), (0.52, 0.035, 0.36), door_mat)
    cube(f"{name} Letter Plate", (x, FRONT_Y - 0.115, 0.74), (0.36, 0.03, 0.08), black_mat)


for x in (-3.0, 3.0):
    add_door("Left" if x < 0 else "Right", x)

for x in (-1.4, 1.4):
    add_window(f"Front Ground Window {x}", x, FRONT_Y - 0.075, 1.7)

for x in (-3.0, -1.4, 1.4, 3.0):
    add_window(f"Front Upper Window {x}", x, FRONT_Y - 0.075, 3.8)
    add_window(f"Back Window Lower {x}", x, BACK_Y + 0.075, 1.7)
    add_window(f"Back Window Upper {x}", x, BACK_Y + 0.075, 3.8)

plane("Left Side Brick Face", [(-4.06, FRONT_Y, 0), (-4.06, BACK_Y, 0), (-4.06, BACK_Y, BODY_HEIGHT), (-4.06, FRONT_Y, BODY_HEIGHT)], brick_mat, (3.6, 3.0))
plane("Right Side Brick Face", [(4.06, BACK_Y, 0), (4.06, FRONT_Y, 0), (4.06, FRONT_Y, BODY_HEIGHT), (4.06, BACK_Y, BODY_HEIGHT)], brick_mat, (3.6, 3.0))

bpy.ops.wm.save_as_mainfile(filepath=str(BLEND_TARGET))
bpy.ops.export_scene.gltf(filepath=str(GLB_TARGET), export_format="GLB", export_apply=True)
bpy.ops.export_scene.gltf(filepath=str(PUBLIC_TARGET), export_format="GLB", export_apply=True)

print(f"Saved {BLEND_TARGET}")
print(f"Exported {GLB_TARGET}")
print(f"Exported {PUBLIC_TARGET}")
