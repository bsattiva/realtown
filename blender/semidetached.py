from pathlib import Path

import bpy

# =========================
# CLEAN SCENE
# =========================

bpy.ops.object.select_all(action='SELECT')
bpy.ops.object.delete(use_global=False)

for collection in (bpy.data.materials, bpy.data.images):
    for item in list(collection):
        if item.users == 0:
            collection.remove(item)

# =========================
# HELPER FUNCTIONS
# =========================

def cube(name, location, dimensions, material=None):
    bpy.ops.mesh.primitive_cube_add(size=1, location=location)

    obj = bpy.context.object
    obj.name = name
    obj.dimensions = dimensions

    bpy.ops.object.transform_apply(
        location=False,
        rotation=False,
        scale=True
    )

    if material:
        if len(obj.data.materials):
            obj.data.materials[0] = material
        else:
            obj.data.materials.append(material)

    # Add collision physics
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

    cube(
        f"{name} Left Frame",
        (x - width / 2 - frame / 2, y, z),
        (frame, depth, height + frame * 2),
        material
    )
    cube(
        f"{name} Right Frame",
        (x + width / 2 + frame / 2, y, z),
        (frame, depth, height + frame * 2),
        material
    )
    cube(
        f"{name} Top Frame",
        (x, y, z + height / 2 + frame / 2),
        (width + frame * 2, depth, frame),
        material
    )
    cube(
        f"{name} Bottom Frame",
        (x, y, z - height / 2 - frame / 2),
        (width + frame * 2, depth, frame),
        material
    )
    cube(
        f"{name} Meeting Rail",
        (x, y, z),
        (width, depth, rail),
        material
    )
    cube(
        f"{name} Center Muntin",
        (x, y, z),
        (muntin, depth, height),
        material
    )

    for offset in (-width / 4, width / 4):
        cube(
            f"{name} Upper Muntin {offset}",
            (x + offset, y, z + height / 4),
            (muntin, depth, height / 2 - rail / 2),
            material
        )
        cube(
            f"{name} Lower Muntin {offset}",
            (x + offset, y, z - height / 4),
            (muntin, depth, height / 2 - rail / 2),
            material
        )

    cube(
        f"{name} Sill",
        (x, y, z - height / 2 - frame * 1.55),
        (width + frame * 3.5, sill_depth, frame),
        material
    )


def create_material(name, color, metallic=0.0, roughness=0.5):
    mat = bpy.data.materials.new(name)
    mat.diffuse_color = color
    mat.use_nodes = True

    bsdf = mat.node_tree.nodes["Principled BSDF"]

    bsdf.inputs["Base Color"].default_value = color
    bsdf.inputs["Metallic"].default_value = metallic
    bsdf.inputs["Roughness"].default_value = roughness

    return mat


def create_glass_material():
    mat = create_material(
        "Transparent Glass",
        (0.62, 0.82, 1.0, 0.28),
        metallic=0.0,
        roughness=0.02
    )
    mat.blend_method = "BLEND"
    mat.use_screen_refraction = True
    mat.show_transparent_back = True
    mat.diffuse_color = (0.62, 0.82, 1.0, 0.28)

    bsdf = mat.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Alpha"].default_value = 0.28
    if "Transmission Weight" in bsdf.inputs:
        bsdf.inputs["Transmission Weight"].default_value = 0.45
    if "IOR" in bsdf.inputs:
        bsdf.inputs["IOR"].default_value = 1.45

    return mat


def create_image_texture_material(name, image_path, fallback_color):
    mat = create_material(name, fallback_color, roughness=0.86)
    nodes = mat.node_tree.nodes
    links = mat.node_tree.links
    bsdf = nodes["Principled BSDF"]

    image = bpy.data.images.load(str(image_path), check_existing=True)
    image.pack()

    image_texture = nodes.new(type="ShaderNodeTexImage")
    bump = nodes.new(type="ShaderNodeBump")

    image_texture.image = image
    image_texture.extension = "REPEAT"
    bump.inputs["Strength"].default_value = 0.045
    bump.inputs["Distance"].default_value = 0.055

    links.new(image_texture.outputs["Color"], bsdf.inputs["Base Color"])
    links.new(image_texture.outputs["Color"], bump.inputs["Height"])
    links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])

    return mat


# =========================
# MATERIALS
# =========================

texture_path = Path(r"C:\Users\Maxim.Karpov\projects\real-world\newest-real\Red-Stock_AdobeRGB-SQ.webp")
door_texture_path = Path(r"C:\Users\Maxim.Karpov\projects\real-world\newest-real\door.png")

brick = create_image_texture_material(
    "Brick",
    texture_path,
    (0.55, 0.25, 0.20, 1)
)

brick_base = create_material(
    "Brick Backing",
    (0.42, 0.20, 0.17, 1),
    roughness=0.9
)

roof_mat = create_material(
    "Roof",
    (0.08, 0.08, 0.08, 1),
    roughness=0.9
)

glass = create_glass_material()

window_frame_mat = create_material(
    "White Painted Wood",
    (0.94, 0.92, 0.86, 1),
    roughness=0.62
)

interior_mat = create_material(
    "Dark Interior",
    (0.035, 0.04, 0.045, 1),
    roughness=0.7
)

door_base_mat = create_material(
    "Door Backing",
    (0.16, 0.09, 0.045, 1),
    roughness=0.8
)

door_mat = create_image_texture_material(
    "Door",
    door_texture_path,
    (0.25, 0.15, 0.07, 1),
)

ground_mat = create_material(
    "Ground",
    (0.45, 0.45, 0.45, 1),
    roughness=1
)

plinth_mat = create_material(
    "Stone Plinth",
    (0.30, 0.29, 0.27, 1),
    roughness=0.95
)

# =========================
# GROUND
# =========================

cube(
    "Ground",
    (0, 0, -0.1),
    (20, 20, 0.2),
    ground_mat
)

# =========================
# HOUSE BODY
# =========================

# Left side
cube(
    "Left House",
    (-2.05, 0, 2.5),
    (4, 5, 5),
    brick_base
)

# Right side
cube(
    "Right House",
    (2.05, 0, 2.5),
    (4, 5, 5),
    brick_base
)

# Shared wall
cube(
    "Shared Wall",
    (0, 0, 2.5),
    (0.15, 5.05, 5.05),
    brick_base
)

front_y = -2.556
back_y = 2.556

front_openings = [
    opening(-3.0, 1.0, 0.8, 2.0, 0.08),
    opening(3.0, 1.0, 0.8, 2.0, 0.08),
    opening(-1.4, 1.7, 0.9, 0.8, 0.08),
    opening(1.4, 1.7, 0.9, 0.8, 0.08),
    opening(-3.0, 3.8, 0.9, 0.8, 0.08),
    opening(-1.4, 3.8, 0.9, 0.8, 0.08),
    opening(1.4, 3.8, 0.9, 0.8, 0.08),
    opening(3.0, 3.8, 0.9, 0.8, 0.08),
]
rear_openings = [
    opening(x, z, 0.9, 0.8, 0.08)
    for x in (-3.0, -1.4, 1.4, 3.0)
    for z in (1.7, 3.8)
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

# =========================
# PLINTH
# =========================

plinth_height = 0.42
plinth_z = plinth_height / 2

for name, x, width in [
    ("Front Left Plinth", -3.80, 0.50),
    ("Front Center Plinth", 0.0, 5.04),
    ("Front Right Plinth", 3.80, 0.50),
]:
    cube(
        name,
        (x, -2.63, plinth_z),
        (width, 0.14, plinth_height),
        plinth_mat
    )

cube(
    "Back Plinth",
    (0, 2.63, plinth_z),
    (8.2, 0.14, plinth_height),
    plinth_mat
)

cube(
    "Left Side Plinth",
    (-4.13, 0, plinth_z),
    (0.14, 5.2, plinth_height),
    plinth_mat
)

cube(
    "Right Side Plinth",
    (4.13, 0, plinth_z),
    (0.14, 5.2, plinth_height),
    plinth_mat
)

# =========================
# ROOF
# =========================

cube(
    "Roof Left",
    (-2.05, 0, 5.35),
    (4.3, 5.3, 0.6),
    roof_mat
)

cube(
    "Roof Right",
    (2.05, 0, 5.35),
    (4.3, 5.3, 0.6),
    roof_mat
)

# =========================
# DOORS + WINDOWS
# =========================

wall_y = -2.55
back_wall_y = 2.60

door_width = 0.8
door_height = 2.0

window_width = 0.9
window_height = 0.8

# -------------------------
# DOORS
# -------------------------

cube(
    "Left Door",
    (-3.0, wall_y, door_height / 2),
    (door_width, 0.1, door_height),
    door_base_mat
)
textured_plane(
    "Left Door Texture",
    [
        (-3.0 - door_width / 2, wall_y - 0.056, 0),
        (-3.0 + door_width / 2, wall_y - 0.056, 0),
        (-3.0 + door_width / 2, wall_y - 0.056, door_height),
        (-3.0 - door_width / 2, wall_y - 0.056, door_height),
    ],
    door_mat
)

cube(
    "Right Door",
    (3.0, wall_y, door_height / 2),
    (door_width, 0.1, door_height),
    door_base_mat
)
textured_plane(
    "Right Door Texture",
    [
        (3.0 - door_width / 2, wall_y - 0.056, 0),
        (3.0 + door_width / 2, wall_y - 0.056, 0),
        (3.0 + door_width / 2, wall_y - 0.056, door_height),
        (3.0 - door_width / 2, wall_y - 0.056, door_height),
    ],
    door_mat
)

# -------------------------
# GROUND FLOOR WINDOWS
# -------------------------

cube(
    "Left Ground Window",
    (-1.4, wall_y - 0.02, 1.7),
    (window_width, 0.08, window_height),
    glass
)
cube(
    "Left Ground Window Interior",
    (-1.4, wall_y + 0.025, 1.7),
    (window_width * 0.9, 0.03, window_height * 0.9),
    interior_mat
)
add_victorian_window_frame(
    "Left Ground Window",
    -1.4,
    wall_y - 0.08,
    1.7,
    window_width,
    window_height,
    window_frame_mat
)

cube(
    "Right Ground Window",
    (1.4, wall_y - 0.02, 1.7),
    (window_width, 0.08, window_height),
    glass
)
cube(
    "Right Ground Window Interior",
    (1.4, wall_y + 0.025, 1.7),
    (window_width * 0.9, 0.03, window_height * 0.9),
    interior_mat
)
add_victorian_window_frame(
    "Right Ground Window",
    1.4,
    wall_y - 0.08,
    1.7,
    window_width,
    window_height,
    window_frame_mat
)

# -------------------------
# UPPER FLOOR WINDOWS
# -------------------------

cube(
    "Left Upper Window 1",
    (-3.0, wall_y - 0.02, 3.8),
    (window_width, 0.08, window_height),
    glass
)
cube(
    "Left Upper Window 1 Interior",
    (-3.0, wall_y + 0.025, 3.8),
    (window_width * 0.9, 0.03, window_height * 0.9),
    interior_mat
)
add_victorian_window_frame(
    "Left Upper Window 1",
    -3.0,
    wall_y - 0.08,
    3.8,
    window_width,
    window_height,
    window_frame_mat
)

cube(
    "Left Upper Window 2",
    (-1.4, wall_y - 0.02, 3.8),
    (window_width, 0.08, window_height),
    glass
)
cube(
    "Left Upper Window 2 Interior",
    (-1.4, wall_y + 0.025, 3.8),
    (window_width * 0.9, 0.03, window_height * 0.9),
    interior_mat
)
add_victorian_window_frame(
    "Left Upper Window 2",
    -1.4,
    wall_y - 0.08,
    3.8,
    window_width,
    window_height,
    window_frame_mat
)

cube(
    "Right Upper Window 1",
    (1.4, wall_y - 0.02, 3.8),
    (window_width, 0.08, window_height),
    glass
)
cube(
    "Right Upper Window 1 Interior",
    (1.4, wall_y + 0.025, 3.8),
    (window_width * 0.9, 0.03, window_height * 0.9),
    interior_mat
)
add_victorian_window_frame(
    "Right Upper Window 1",
    1.4,
    wall_y - 0.08,
    3.8,
    window_width,
    window_height,
    window_frame_mat
)

cube(
    "Right Upper Window 2",
    (3.0, wall_y - 0.02, 3.8),
    (window_width, 0.08, window_height),
    glass
)
cube(
    "Right Upper Window 2 Interior",
    (3.0, wall_y + 0.025, 3.8),
    (window_width * 0.9, 0.03, window_height * 0.9),
    interior_mat
)
add_victorian_window_frame(
    "Right Upper Window 2",
    3.0,
    wall_y - 0.08,
    3.8,
    window_width,
    window_height,
    window_frame_mat
)

# -------------------------
# REAR WINDOWS
# -------------------------

for label, x in [
    ("Far Left", -3.0),
    ("Left", -1.4),
    ("Right", 1.4),
    ("Far Right", 3.0),
]:
    cube(
        f"{label} Rear Ground Window",
        (x, back_wall_y, 1.7),
        (window_width, 0.08, window_height),
        glass
    )
    cube(
        f"{label} Rear Ground Window Interior",
        (x, back_wall_y - 0.045, 1.7),
        (window_width * 0.9, 0.03, window_height * 0.9),
        interior_mat
    )
    add_victorian_window_frame(
        f"{label} Rear Ground Window",
        x,
        back_wall_y + 0.08,
        1.7,
        window_width,
        window_height,
        window_frame_mat
    )

    cube(
        f"{label} Rear Upper Window",
        (x, back_wall_y, 3.8),
        (window_width, 0.08, window_height),
        glass
    )
    cube(
        f"{label} Rear Upper Window Interior",
        (x, back_wall_y - 0.045, 3.8),
        (window_width * 0.9, 0.03, window_height * 0.9),
        interior_mat
    )
    add_victorian_window_frame(
        f"{label} Rear Upper Window",
        x,
        back_wall_y + 0.08,
        3.8,
        window_width,
        window_height,
        window_frame_mat
    )

# =========================
# LIGHTING
# =========================

bpy.ops.object.light_add(
    type='SUN',
    location=(0, -10, 10)
)

sun = bpy.context.object
sun.data.energy = 5

# =========================
# CAMERA
# =========================

bpy.ops.object.camera_add(
    location=(0, -14, 6),
    rotation=(1.2, 0, 0)
)

camera = bpy.context.object
bpy.context.scene.camera = camera

# =========================
# WORLD SETTINGS
# =========================

bpy.context.scene.gravity = (0, 0, -9.81)

# =========================
# RENDER SETTINGS
# =========================

scene = bpy.context.scene
scene.render.engine = 'BLENDER_EEVEE_NEXT'

print("Semi-detached house created successfully.")
