from pathlib import Path
import math

import bpy

ROOT = Path(r"C:\Users\Maxim.Karpov\projects\real-world\newest-real")
BRICK_TEXTURE = ROOT / "Red-Stock_AdobeRGB-SQ.webp"
GLB_TARGET = ROOT / "blender" / "georgian_cottage.glb"
BLEND_TARGET = ROOT / "blender" / "georgian_cottage.blend"
PUBLIC_TARGET = ROOT / "real" / "public" / "models" / "georgian_cottage.glb"


bpy.ops.object.select_all(action="SELECT")
bpy.ops.object.delete()


def create_material(name, color, metallic=0.0, roughness=0.55):
    mat = bpy.data.materials.new(name)
    mat.diffuse_color = color
    mat.use_nodes = True
    bsdf = mat.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Base Color"].default_value = color
    bsdf.inputs["Metallic"].default_value = metallic
    bsdf.inputs["Roughness"].default_value = roughness
    return mat


def create_image_material(name, image_path, fallback_color, roughness=0.82):
    mat = create_material(name, fallback_color, roughness=roughness)
    if not image_path.exists():
        return mat

    nodes = mat.node_tree.nodes
    links = mat.node_tree.links
    bsdf = nodes["Principled BSDF"]
    image = bpy.data.images.load(str(image_path), check_existing=True)
    image.pack()

    tex = nodes.new("ShaderNodeTexImage")
    tex.image = image
    bump = nodes.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = 0.035
    bump.inputs["Distance"].default_value = 0.045
    links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
    links.new(tex.outputs["Color"], bump.inputs["Height"])
    links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
    return mat


def create_glass_material():
    mat = create_material("Soft Transparent Glass", (0.62, 0.78, 0.88, 0.32), roughness=0.04)
    mat.blend_method = "BLEND"
    mat.show_transparent_back = True
    bsdf = mat.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Alpha"].default_value = 0.32
    return mat


def cube(name, location, dimensions, material=None):
    bpy.ops.mesh.primitive_cube_add(size=1, location=location)
    obj = bpy.context.object
    obj.name = name
    obj.dimensions = dimensions
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if material:
        obj.data.materials.append(material)
    return obj


def textured_plane(name, vertices, material, uv_repeat=(1.0, 1.0)):
    mesh = bpy.data.meshes.new(f"{name} Mesh")
    mesh.from_pydata(vertices, [], [(0, 1, 2, 3)])
    mesh.update()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    obj.data.materials.append(material)

    uv_layer = mesh.uv_layers.new(name="UVMap")
    for loop, uv in zip(uv_layer.data, ((0, 0), (uv_repeat[0], 0), uv_repeat, (0, uv_repeat[1]))):
        loop.uv = uv
    return obj


def add_roof_mesh(name, width, depth, eave, wall_height, ridge_height, material):
    half_width = width / 2 + eave
    half_depth = depth / 2 + eave
    z_eave = wall_height + 0.05
    z_ridge = ridge_height
    vertices = [
        (-half_width, -half_depth, z_eave),
        (half_width, -half_depth, z_eave),
        (0, -half_depth, z_ridge),
        (-half_width, half_depth, z_eave),
        (half_width, half_depth, z_eave),
        (0, half_depth, z_ridge),
    ]
    faces = [
        (0, 3, 5, 2),
        (1, 2, 5, 4),
        (0, 1, 4, 3),
    ]
    mesh = bpy.data.meshes.new(f"{name} Mesh")
    mesh.from_pydata(vertices, [], faces)
    mesh.update()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    obj.data.materials.append(material)
    return obj


def add_gable_wall(name, y, width, wall_height, ridge_height, material):
    half_width = width / 2
    vertices = [
        (-half_width, y, wall_height),
        (half_width, y, wall_height),
        (0, y, ridge_height - 0.06),
    ]
    mesh = bpy.data.meshes.new(f"{name} Mesh")
    mesh.from_pydata(vertices, [], [(0, 1, 2)])
    mesh.update()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    obj.data.materials.append(material)
    return obj


def add_roof_tiles(width, depth, eave, wall_height, ridge_height, material):
    half_depth = depth / 2 + eave
    z_eave = wall_height + 0.08
    rise = ridge_height - z_eave
    run = width / 2 + eave
    angle = math.atan2(rise, run)
    tile_count = 13
    for side in (-1, 1):
        for i in range(tile_count):
            t = (i + 0.55) / tile_count
            x = side * run * (1 - t)
            z = z_eave + rise * t + 0.025
            tile = cube(
                f"Roof Tile Row {side}.{i}",
                (x, 0, z),
                (0.045, half_depth * 2.04, 0.055),
                material,
            )
            tile.rotation_euler[1] = -side * angle


def add_victorian_window(name, x, y, z, width, height, direction, frame_mat, glass_mat, interior_mat):
    frame = 0.085
    depth = 0.07
    rail = 0.055
    muntin = 0.032
    cube(f"{name} Interior", (x, y - direction * 0.02, z), (width, depth, height), interior_mat)
    cube(f"{name} Glass", (x, y + direction * 0.005, z), (width * 0.92, 0.025, height * 0.92), glass_mat)
    cube(f"{name} Left Frame", (x - width / 2 - frame / 2, y + direction * 0.04, z), (frame, depth, height + frame * 2), frame_mat)
    cube(f"{name} Right Frame", (x + width / 2 + frame / 2, y + direction * 0.04, z), (frame, depth, height + frame * 2), frame_mat)
    cube(f"{name} Top Frame", (x, y + direction * 0.04, z + height / 2 + frame / 2), (width + frame * 2, depth, frame), frame_mat)
    cube(f"{name} Bottom Frame", (x, y + direction * 0.04, z - height / 2 - frame / 2), (width + frame * 2, depth, frame), frame_mat)
    cube(f"{name} Meeting Rail", (x, y + direction * 0.055, z), (width, depth, rail), frame_mat)
    cube(f"{name} Center Muntin", (x, y + direction * 0.055, z), (muntin, depth, height), frame_mat)
    for offset in (-width / 4, width / 4):
        cube(f"{name} Upper Muntin {offset}", (x + offset, y + direction * 0.06, z + height / 4), (muntin, depth, height / 2 - rail / 2), frame_mat)
        cube(f"{name} Lower Muntin {offset}", (x + offset, y + direction * 0.06, z - height / 4), (muntin, depth, height / 2 - rail / 2), frame_mat)
    cube(f"{name} Sill", (x, y + direction * 0.09, z - height / 2 - frame * 1.55), (width + frame * 3.4, 0.18, frame), frame_mat)


def add_door(name, x, y, z, direction, material, brass_mat):
    width = 0.92
    height = 2.08
    cube(f"{name} Door Slab", (x, y, z + height / 2), (width, 0.12, height), material)
    for panel_z in (z + 0.55, z + 1.35):
        cube(f"{name} Raised Panel {panel_z}", (x, y + direction * 0.09, panel_z), (width * 0.62, 0.045, 0.48), material)
        cube(f"{name} Panel Inset {panel_z}", (x, y + direction * 0.13, panel_z), (width * 0.48, 0.035, 0.32), material)
    cube(f"{name} Letter Plate", (x, y + direction * 0.105, z + 0.68), (0.38, 0.035, 0.11), brass_mat)
    cube(f"{name} Knob", (x + width * 0.34, y + direction * 0.12, z + 1.05), (0.09, 0.05, 0.09), brass_mat)


def add_glass_door(name, x, y, z, direction, frame_mat, glass_mat, brass_mat):
    width = 0.96
    height = 2.12
    frame = 0.075
    cube(f"{name} Glass", (x, y + direction * 0.03, z + height / 2), (width * 0.78, 0.025, height * 0.78), glass_mat)
    cube(f"{name} Left Stile", (x - width / 2, y + direction * 0.06, z + height / 2), (frame, 0.07, height), frame_mat)
    cube(f"{name} Right Stile", (x + width / 2, y + direction * 0.06, z + height / 2), (frame, 0.07, height), frame_mat)
    cube(f"{name} Top Rail", (x, y + direction * 0.06, z + height - frame / 2), (width + frame, 0.07, frame), frame_mat)
    cube(f"{name} Bottom Rail", (x, y + direction * 0.06, z + frame / 2), (width + frame, 0.07, frame), frame_mat)
    cube(f"{name} Centre Rail", (x, y + direction * 0.065, z + height * 0.52), (width, 0.07, frame * 0.75), frame_mat)
    cube(f"{name} Centre Muntin", (x, y + direction * 0.07, z + height / 2), (frame * 0.65, 0.07, height * 0.82), frame_mat)
    cube(f"{name} Handle", (x + width * 0.32, y + direction * 0.105, z + 1.02), (0.07, 0.035, 0.16), brass_mat)


def add_porch(name, x, y, direction, material, roof_mat):
    cube(f"{name} Left Post", (x - 0.62, y + direction * 0.42, 1.06), (0.12, 0.12, 2.12), material)
    cube(f"{name} Right Post", (x + 0.62, y + direction * 0.42, 1.06), (0.12, 0.12, 2.12), material)
    cube(f"{name} Lintel", (x, y + direction * 0.42, 2.12), (1.48, 0.16, 0.16), material)
    cube(f"{name} Step", (x, y + direction * 0.75, 0.08), (1.6, 0.7, 0.16), material)
    porch_roof = cube(f"{name} Porch Roof", (x, y + direction * 0.45, 2.33), (1.65, 0.9, 0.18), roof_mat)
    porch_roof.rotation_euler[0] = math.radians(-direction * 4)


def add_conservatory(name, x, wall_y, width, depth, frame_mat, glass_mat, roof_mat):
    back_y = wall_y + depth
    side_depth = depth
    height = 2.25
    roof_height = 2.52
    frame = 0.075

    cube(f"{name} Floor", (x, wall_y + depth / 2, 0.06), (width, depth, 0.12), plinth_mat)

    for px in (x - width / 2, x + width / 2):
        cube(f"{name} Rear Corner Post {px}", (px, back_y, height / 2), (frame, frame, height), frame_mat)
        cube(f"{name} Wall Post {px}", (px, wall_y + 0.08, height / 2), (frame, frame, height), frame_mat)
    cube(f"{name} Rear Top Rail", (x, back_y, height), (width + frame, frame, frame), frame_mat)
    cube(f"{name} Rear Bottom Rail", (x, back_y, 0.42), (width + frame, frame, frame), frame_mat)
    cube(f"{name} Left Top Rail", (x - width / 2, wall_y + depth / 2, height), (frame, side_depth, frame), frame_mat)
    cube(f"{name} Right Top Rail", (x + width / 2, wall_y + depth / 2, height), (frame, side_depth, frame), frame_mat)

    cube(f"{name} Left Glass", (x - width / 2, wall_y + depth / 2, 1.24), (0.025, side_depth * 0.92, 1.62), glass_mat)
    cube(f"{name} Right Glass", (x + width / 2, wall_y + depth / 2, 1.24), (0.025, side_depth * 0.92, 1.62), glass_mat)
    cube(f"{name} Rear Left Glass", (x - width * 0.32, back_y + 0.01, 1.24), (width * 0.28, 0.025, 1.62), glass_mat)
    cube(f"{name} Rear Right Glass", (x + width * 0.32, back_y + 0.01, 1.24), (width * 0.28, 0.025, 1.62), glass_mat)

    door_width = width * 0.42
    cube(f"{name} French Door Left Glass", (x - door_width / 4, back_y + 0.04, 1.08), (door_width / 2 - 0.06, 0.025, 1.42), glass_mat)
    cube(f"{name} French Door Right Glass", (x + door_width / 4, back_y + 0.04, 1.08), (door_width / 2 - 0.06, 0.025, 1.42), glass_mat)
    cube(f"{name} French Door Left Outer", (x - door_width / 2, back_y + 0.075, 1.08), (frame, frame, 1.78), frame_mat)
    cube(f"{name} French Door Right Outer", (x + door_width / 2, back_y + 0.075, 1.08), (frame, frame, 1.78), frame_mat)
    cube(f"{name} French Door Centre", (x, back_y + 0.08, 1.08), (frame, frame, 1.78), frame_mat)
    cube(f"{name} French Door Top", (x, back_y + 0.08, 1.95), (door_width + frame, frame, frame), frame_mat)
    cube(f"{name} French Door Bottom", (x, back_y + 0.08, 0.22), (door_width + frame, frame, frame), frame_mat)
    cube(f"{name} Door Handles", (x, back_y + 0.12, 1.05), (0.16, 0.04, 0.06), brass_mat)

    roof = cube(f"{name} Glass Lean-to Roof", (x, wall_y + depth / 2, roof_height), (width + 0.22, depth + 0.16, 0.08), glass_mat)
    roof.rotation_euler[0] = math.radians(-8)
    cube(f"{name} Rear Roof Fascia", (x, back_y + 0.06, height + 0.1), (width + 0.26, 0.08, 0.11), roof_mat)


brick_mat = create_material("Warm Limewashed Wall", (0.86, 0.82, 0.66, 1), roughness=0.86)
white_mat = create_material("Painted White Timber", (0.88, 0.86, 0.79, 1), roughness=0.72)
blue_mat = create_material("Dark Blue Door", (0.02, 0.07, 0.18, 1), roughness=0.48)
glass_mat = create_glass_material()
interior_mat = create_material("Dark Interior", (0.035, 0.045, 0.05, 1), roughness=0.9)
plinth_mat = create_material("Stone Plinth", (0.50, 0.50, 0.46, 1), roughness=0.84)
roof_mat = create_material("Terracotta Roof Tiles", (0.48, 0.16, 0.08, 1), roughness=0.88)
tile_edge_mat = create_material("Weathered Tile Edges", (0.32, 0.10, 0.055, 1), roughness=0.9)
brass_mat = create_material("Aged Brass", (0.74, 0.50, 0.18, 1), metallic=0.45, roughness=0.35)


WIDTH = 7.6
DEPTH = 5.2
WALL_HEIGHT = 5.2
RIDGE_HEIGHT = 7.05
FRONT_Y = -DEPTH / 2
BACK_Y = DEPTH / 2
ROOF_EAVE = 0.42


def roof_z_at_x(x):
    z_eave = WALL_HEIGHT + 0.08
    run = WIDTH / 2 + ROOF_EAVE
    rise = RIDGE_HEIGHT - z_eave
    return z_eave + rise * (1 - min(abs(x) / run, 1))

cube("Cottage Main Brick Volume", (0, 0, WALL_HEIGHT / 2), (WIDTH, DEPTH, WALL_HEIGHT), brick_mat)
front_plinth_gap = 1.62
front_plinth_side_width = (WIDTH + 0.18 - front_plinth_gap) / 2
cube("Front Stone Plinth Left", (-(front_plinth_gap + front_plinth_side_width) / 2, FRONT_Y - 0.055, 0.38), (front_plinth_side_width, 0.16, 0.55), plinth_mat)
cube("Front Stone Plinth Right", ((front_plinth_gap + front_plinth_side_width) / 2, FRONT_Y - 0.055, 0.38), (front_plinth_side_width, 0.16, 0.55), plinth_mat)
cube("Back Stone Plinth", (0, BACK_Y + 0.055, 0.38), (WIDTH + 0.18, 0.16, 0.55), plinth_mat)
cube("Left Stone Plinth", (-WIDTH / 2 - 0.055, 0, 0.38), (0.16, DEPTH, 0.55), plinth_mat)
cube("Right Stone Plinth", (WIDTH / 2 + 0.055, 0, 0.38), (0.16, DEPTH, 0.55), plinth_mat)

add_gable_wall("Front Brick Gable", FRONT_Y - 0.025, WIDTH, WALL_HEIGHT, RIDGE_HEIGHT, brick_mat)
add_gable_wall("Back Brick Gable", BACK_Y + 0.025, WIDTH, WALL_HEIGHT, RIDGE_HEIGHT, brick_mat)
add_roof_mesh("Gable Tiled Roof", WIDTH, DEPTH, 0.42, WALL_HEIGHT, RIDGE_HEIGHT, roof_mat)
add_roof_tiles(WIDTH, DEPTH, 0.42, WALL_HEIGHT, RIDGE_HEIGHT, tile_edge_mat)
cube("Ridge Tile", (0, 0, RIDGE_HEIGHT + 0.04), (0.22, DEPTH + 0.92, 0.14), tile_edge_mat)

front_windows = [(-2.45, 1.45), (2.45, 1.45), (-2.45, 3.65), (0, 3.65), (2.45, 3.65)]
for index, (x, z) in enumerate(front_windows, start=1):
    add_victorian_window(f"Front Window {index}", x, FRONT_Y - 0.04, z, 0.95, 0.9, -1, white_mat, glass_mat, interior_mat)

back_windows = [(-2.45, 1.45), (0, 1.45), (-2.45, 3.65), (0, 3.65), (2.45, 3.65)]
for index, (x, z) in enumerate(back_windows, start=1):
    add_victorian_window(f"Back Window {index}", x, BACK_Y + 0.04, z, 0.95, 0.9, 1, white_mat, glass_mat, interior_mat)

add_victorian_window("Front Attic Window", 0, FRONT_Y - 0.04, 6.22, 0.64, 0.52, -1, white_mat, glass_mat, interior_mat)
add_victorian_window("Back Attic Window", 0, BACK_Y + 0.04, 6.22, 0.64, 0.52, 1, white_mat, glass_mat, interior_mat)

add_door("Front Dark Blue Door", 0, FRONT_Y - 0.06, 0, -1, blue_mat, brass_mat)
add_porch("Front Door Porch", 0, FRONT_Y, -1, white_mat, roof_mat)
add_glass_door("Conservatory House Glass Door", 2.35, BACK_Y + 0.08, 0, 1, white_mat, glass_mat, brass_mat)
add_conservatory("Rear Right Conservatory", 2.35, BACK_Y + 0.12, 2.45, 1.9, white_mat, glass_mat, roof_mat)

left_chimney_base = roof_z_at_x(-2.45) - 0.08
right_chimney_base = roof_z_at_x(2.45) - 0.08
cube("Left Chimney", (-2.45, 0.45, left_chimney_base + 0.55), (0.45, 0.45, 1.1), brick_mat)
cube("Left Chimney Cap", (-2.45, 0.45, left_chimney_base + 1.15), (0.62, 0.62, 0.16), plinth_mat)
cube("Right Chimney", (2.45, -0.45, right_chimney_base + 0.55), (0.45, 0.45, 1.1), brick_mat)
cube("Right Chimney Cap", (2.45, -0.45, right_chimney_base + 1.15), (0.62, 0.62, 0.16), plinth_mat)

bpy.ops.object.light_add(type="SUN", location=(0, -6, 10))
bpy.context.object.name = "Cottage Sun"
bpy.context.object.data.energy = 2.0

bpy.ops.object.camera_add(location=(8, -9, 6), rotation=(math.radians(62), 0, math.radians(42)))
bpy.context.scene.camera = bpy.context.object

bpy.ops.wm.save_as_mainfile(filepath=str(BLEND_TARGET))
bpy.ops.export_scene.gltf(filepath=str(GLB_TARGET), export_format="GLB", export_apply=True)
bpy.ops.export_scene.gltf(filepath=str(PUBLIC_TARGET), export_format="GLB", export_apply=True)

print(f"Saved {BLEND_TARGET}")
print(f"Exported {GLB_TARGET}")
print(f"Exported {PUBLIC_TARGET}")
