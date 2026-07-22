from pathlib import Path

import bpy

bpy.ops.object.delete()

for collection in (bpy.data.materials, bpy.data.images):
    for item in list(collection):
        if item.users == 0:
            collection.remove(item)

def cube(name, loc, scale, material=None):
    bpy.ops.mesh.primitive_cube_add(size=1, location=loc)
    obj = bpy.context.object
    obj.name = name
    obj.dimensions = scale
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)

    if material:
        obj.data.materials.append(material)

    bpy.ops.rigidbody.object_add()
    obj.rigid_body.type = 'PASSIVE'
    obj.rigid_body.collision_shape = 'BOX'

    return obj

def textured_plane(name, vertices, material, uv_repeat=(1.0, 1.0)):
    mesh = bpy.data.meshes.new(f"{name} Mesh")
    mesh.from_pydata(vertices, [], [(0, 1, 2, 3)])
    mesh.update()

    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    obj.data.materials.append(material)

    uv_layer = mesh.uv_layers.new(name="UVMap")
    u_repeat, v_repeat = uv_repeat
    for loop, uv in zip(
        uv_layer.data,
        ((0, 0), (u_repeat, 0), (u_repeat, v_repeat), (0, v_repeat))
    ):
        loop.uv = uv

    return obj

def textured_wall_panels(name_prefix, y, x_min, x_max, z_min, z_max, openings, material, uv_repeat):
    x_cuts = sorted({x_min, x_max, *(x for opening in openings for x in opening[:2])})
    z_cuts = sorted({z_min, z_max, *(z for opening in openings for z in opening[2:])})
    u_repeat, v_repeat = uv_repeat

    panel_index = 0
    for x1, x2 in zip(x_cuts, x_cuts[1:]):
        if x2 <= x_min or x1 >= x_max:
            continue

        x1 = max(x1, x_min)
        x2 = min(x2, x_max)

        for z1, z2 in zip(z_cuts, z_cuts[1:]):
            if z2 <= z_min or z1 >= z_max:
                continue

            z1 = max(z1, z_min)
            z2 = min(z2, z_max)
            center_x = (x1 + x2) / 2
            center_z = (z1 + z2) / 2
            is_opening = any(
                ox1 < center_x < ox2 and oz1 < center_z < oz2
                for ox1, ox2, oz1, oz2 in openings
            )

            if is_opening:
                continue

            u1 = ((x1 - x_min) / (x_max - x_min)) * u_repeat
            u2 = ((x2 - x_min) / (x_max - x_min)) * u_repeat
            v1 = ((z1 - z_min) / (z_max - z_min)) * v_repeat
            v2 = ((z2 - z_min) / (z_max - z_min)) * v_repeat

            mesh = bpy.data.meshes.new(f"{name_prefix} Panel {panel_index} Mesh")
            mesh.from_pydata(
                [(x1, y, z1), (x2, y, z1), (x2, y, z2), (x1, y, z2)],
                [],
                [(0, 1, 2, 3)]
            )
            mesh.update()

            obj = bpy.data.objects.new(f"{name_prefix} Panel {panel_index}", mesh)
            bpy.context.collection.objects.link(obj)
            obj.data.materials.append(material)

            uv_layer = mesh.uv_layers.new(name="UVMap")
            for loop, uv in zip(uv_layer.data, ((u1, v1), (u2, v1), (u2, v2), (u1, v2))):
                loop.uv = uv

            panel_index += 1

def opening(cx, cz, width, height, padding=0.08):
    half_width = width / 2 + padding
    half_height = height / 2 + padding
    return (cx - half_width, cx + half_width, cz - half_height, cz + half_height)

def add_victorian_window_frame(name, x, y, z, width, height, material):
    frame = 0.085
    rail = 0.06
    muntin = 0.035
    depth = 0.075
    sill_depth = 0.16

    cube(f"{name} left frame", (x - width / 2 - frame / 2, y, z), (frame, depth, height + frame * 2), material)
    cube(f"{name} right frame", (x + width / 2 + frame / 2, y, z), (frame, depth, height + frame * 2), material)
    cube(f"{name} top frame", (x, y, z + height / 2 + frame / 2), (width + frame * 2, depth, frame), material)
    cube(f"{name} bottom frame", (x, y, z - height / 2 - frame / 2), (width + frame * 2, depth, frame), material)
    cube(f"{name} meeting rail", (x, y, z), (width, depth, rail), material)
    cube(f"{name} center muntin", (x, y, z), (muntin, depth, height), material)

    for offset in (-width / 4, width / 4):
        cube(f"{name} upper muntin {offset}", (x + offset, y, z + height / 4), (muntin, depth, height / 2 - rail / 2), material)
        cube(f"{name} lower muntin {offset}", (x + offset, y, z - height / 4), (muntin, depth, height / 2 - rail / 2), material)

    cube(f"{name} sill", (x, y, z - height / 2 - frame * 1.55), (width + frame * 3.5, sill_depth, frame), material)

def mat(name, color):
    m = bpy.data.materials.new(name)
    m.diffuse_color = color
    return m

def glass_mat():
    material = bpy.data.materials.new("Transparent glass")
    material.diffuse_color = (0.62, 0.82, 1.0, 0.28)
    material.use_nodes = True
    material.blend_method = "BLEND"
    material.use_screen_refraction = True
    material.show_transparent_back = True

    bsdf = material.node_tree.nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = (0.62, 0.82, 1.0, 0.28)
    bsdf.inputs["Alpha"].default_value = 0.28
    bsdf.inputs["Roughness"].default_value = 0.02
    if "Transmission Weight" in bsdf.inputs:
        bsdf.inputs["Transmission Weight"].default_value = 0.45
    if "IOR" in bsdf.inputs:
        bsdf.inputs["IOR"].default_value = 1.45

    return material

def brickwork_mat():
    material = bpy.data.materials.new("Brickwork")
    material.diffuse_color = (0.56, 0.17, 0.09, 1)
    material.use_nodes = True

    nodes = material.node_tree.nodes
    links = material.node_tree.links

    bsdf = nodes.get("Principled BSDF")
    bsdf.inputs["Roughness"].default_value = 0.82

    texture_path = Path(r"C:\Users\Maxim.Karpov\projects\real-world\newest-real\Red-Stock_AdobeRGB-SQ.webp")
    image = bpy.data.images.load(str(texture_path), check_existing=True)
    image.pack()

    brick_texture = nodes.new(type="ShaderNodeTexImage")
    brick_texture.image = image
    brick_texture.extension = "REPEAT"

    bump = nodes.new(type="ShaderNodeBump")
    bump.inputs["Strength"].default_value = 0.045
    bump.inputs["Distance"].default_value = 0.055

    links.new(brick_texture.outputs["Color"], bsdf.inputs["Base Color"])
    links.new(brick_texture.outputs["Color"], bump.inputs["Height"])
    links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])

    return material

def image_mat(name, texture_path, fallback_color):
    material = bpy.data.materials.new(name)
    material.diffuse_color = fallback_color
    material.use_nodes = True

    nodes = material.node_tree.nodes
    links = material.node_tree.links

    bsdf = nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = fallback_color
    bsdf.inputs["Roughness"].default_value = 0.82

    image = bpy.data.images.load(str(texture_path), check_existing=True)
    image.pack()

    texture = nodes.new(type="ShaderNodeTexImage")
    texture.image = image
    texture.extension = "REPEAT"

    links.new(texture.outputs["Color"], bsdf.inputs["Base Color"])

    return material

brick = brickwork_mat()
brick_base = mat("Brick backing", (0.42, 0.20, 0.17, 1))
roof_mat = mat("Dark roof tiles", (0.05, 0.05, 0.05, 1))
glass = glass_mat()
window_frame_mat = mat("White painted wood", (0.94, 0.92, 0.86, 1))
interior_mat = mat("Dark interior", (0.035, 0.04, 0.045, 1))
door_base_mat = mat("Door backing", (0.16, 0.09, 0.045, 1))
door_mat = image_mat(
    "Door",
    Path(r"C:\Users\Maxim.Karpov\projects\real-world\newest-real\door.png"),
    (0.25, 0.15, 0.07, 1)
)
plinth_mat = mat("Stone plinth", (0.30, 0.29, 0.27, 1))

# Ground
cube("Ground", (0, 0, -0.05), (16, 12, 0.1))

# Main semi-detached block
cube("Left house block", (-2.05, 0, 2.5), (4, 5, 5), brick_base)
cube("Right house block", (2.05, 0, 2.5), (4, 5, 5), brick_base)

# Shared party wall
cube("Shared dividing wall", (0, 0, 2.5), (0.15, 5.1, 5.1), brick_base)

front_y = -2.556
back_y = 2.556
front_openings = [
    opening(-3.0, 1.0, 0.8, 2.0, 0.08),
    opening(3.0, 1.0, 0.8, 2.0, 0.08),
    *(opening(x, 2.0, 0.9, 0.8, 0.08) for x in [-1.4, -3.0, 1.4, 3.0]),
    *(opening(x, 3.8, 0.9, 0.8, 0.08) for x in [-1.4, -3.0, 1.4, 3.0]),
]
rear_openings = [
    opening(x, z, 0.9, 0.8, 0.08)
    for x in [-3.0, -1.4, 1.4, 3.0]
    for z in [1.7, 3.8]
]
textured_wall_panels(
    "Front Brick Texture",
    front_y,
    -4.05,
    4.05,
    0,
    5.0,
    front_openings,
    brick,
    uv_repeat=(5.8, 3.0)
)
textured_wall_panels(
    "Back Brick Texture",
    back_y,
    -4.05,
    4.05,
    0,
    5.0,
    rear_openings,
    brick,
    uv_repeat=(5.8, 3.0)
)
textured_plane(
    "Left Side Brick Texture",
    [(-4.056, -2.5, 0), (-4.056, 2.5, 0), (-4.056, 2.5, 5.0), (-4.056, -2.5, 5.0)],
    brick,
    uv_repeat=(3.6, 3.0)
)
textured_plane(
    "Right Side Brick Texture",
    [(4.056, 2.5, 0), (4.056, -2.5, 0), (4.056, -2.5, 5.0), (4.056, 2.5, 5.0)],
    brick,
    uv_repeat=(3.6, 3.0)
)

# Plinth
plinth_height = 0.42
plinth_z = plinth_height / 2
for name, x, width in [
    ("Front left plinth", -3.80, 0.50),
    ("Front center plinth", 0.0, 5.04),
    ("Front right plinth", 3.80, 0.50),
]:
    cube(name, (x, -2.63, plinth_z), (width, 0.14, plinth_height), plinth_mat)

cube("Back plinth", (0, 2.63, plinth_z), (8.2, 0.14, plinth_height), plinth_mat)
cube("Left side plinth", (-4.13, 0, plinth_z), (0.14, 5.2, plinth_height), plinth_mat)
cube("Right side plinth", (4.13, 0, plinth_z), (0.14, 5.2, plinth_height), plinth_mat)

# Roofs
cube("Left roof", (-2.05, 0, 5.4), (4.4, 5.4, 0.6), roof_mat)
cube("Right roof", (2.05, 0, 5.4), (4.4, 5.4, 0.6), roof_mat)

# Doors
cube("Left front door", (-3, -2.55, 1), (0.8, 0.1, 2), door_base_mat)
textured_plane(
    "Left Door Texture",
    [(-3.4, -2.606, 0), (-2.6, -2.606, 0), (-2.6, -2.606, 2), (-3.4, -2.606, 2)],
    door_mat
)
cube("Right front door", (3, -2.55, 1), (0.8, 0.1, 2), door_base_mat)
textured_plane(
    "Right Door Texture",
    [(2.6, -2.606, 0), (3.4, -2.606, 0), (3.4, -2.606, 2), (2.6, -2.606, 2)],
    door_mat
)

# Windows
for x in [-1.4, -3.0, 1.4, 3.0]:
    cube("Window", (x, -2.6, 2.0), (0.9, 0.08, 0.8), glass)
    cube("Window interior", (x, -2.525, 2.0), (0.81, 0.03, 0.72), interior_mat)
    add_victorian_window_frame("Window", x, -2.63, 2.0, 0.9, 0.8, window_frame_mat)
    cube("Upper window", (x, -2.6, 3.8), (0.9, 0.08, 0.8), glass)
    cube("Upper window interior", (x, -2.525, 3.8), (0.81, 0.03, 0.72), interior_mat)
    add_victorian_window_frame("Upper window", x, -2.63, 3.8, 0.9, 0.8, window_frame_mat)

# Rear windows
for x in [-3.0, -1.4, 1.4, 3.0]:
    cube("Rear window", (x, 2.6, 1.7), (0.9, 0.08, 0.8), glass)
    cube("Rear window interior", (x, 2.555, 1.7), (0.81, 0.03, 0.72), interior_mat)
    add_victorian_window_frame("Rear window", x, 2.68, 1.7, 0.9, 0.8, window_frame_mat)
    cube("Upper rear window", (x, 2.6, 3.8), (0.9, 0.08, 0.8), glass)
    cube("Upper rear window interior", (x, 2.555, 3.8), (0.81, 0.03, 0.72), interior_mat)
    add_victorian_window_frame("Upper rear window", x, 2.68, 3.8, 0.9, 0.8, window_frame_mat)

# Add sun and camera
bpy.ops.object.light_add(type='SUN', location=(0, -4, 8))
bpy.context.object.name = "Sun"

bpy.ops.object.camera_add(location=(0, -12, 7), rotation=(1.1, 0, 0))
bpy.context.scene.camera = bpy.context.object

# Set gravity
bpy.context.scene.gravity = (0, 0, -9.81)
