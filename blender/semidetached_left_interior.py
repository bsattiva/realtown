from pathlib import Path
from math import atan2, radians

import bpy
from mathutils import Vector

ROOT = Path(r"C:\Users\Maxim.Karpov\projects\real-world\newest-real")
BRICK_TEXTURE = ROOT / "Red-Stock_AdobeRGB-SQ.webp"
BLEND_TARGET = ROOT / "blender" / "semidetached_left_interior.blend"
GLB_TARGET = ROOT / "blender" / "semidetached_left_interior.glb"
PUBLIC_TARGET = ROOT / "real" / "public" / "models" / "semidetached_left_interior.glb"


bpy.ops.object.select_all(action="SELECT")
bpy.ops.object.delete()


PLAN_SCALE = 1.7
PLAN_CENTER_X = -3.2
PLAN_CENTER_Y = 0.0


def scale_plan_location(location):
    x, y, z = location
    return (
        PLAN_CENTER_X + (x - PLAN_CENTER_X) * PLAN_SCALE,
        PLAN_CENTER_Y + (y - PLAN_CENTER_Y) * PLAN_SCALE,
        z,
    )


def scale_plan_dimensions(dimensions):
    x, y, z = dimensions
    return (x * PLAN_SCALE, y * PLAN_SCALE, z)


def scale_plan_vertex(vertex):
    x, y, z = vertex
    return (
        PLAN_CENTER_X + (x - PLAN_CENTER_X) * PLAN_SCALE,
        PLAN_CENTER_Y + (y - PLAN_CENTER_Y) * PLAN_SCALE,
        z,
    )


def material(name, color, roughness=0.65, metallic=0.0, alpha=1.0):
    mat = bpy.data.materials.new(name)
    mat.diffuse_color = (*color[:3], alpha)
    mat.use_nodes = True
    bsdf = mat.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Base Color"].default_value = (*color[:3], alpha)
    bsdf.inputs["Roughness"].default_value = roughness
    bsdf.inputs["Metallic"].default_value = metallic
    if alpha < 1:
        bsdf.inputs["Alpha"].default_value = alpha
        mat.blend_method = "BLEND"
        mat.use_screen_refraction = True
        mat.show_transparent_back = True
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
    bpy.ops.mesh.primitive_cube_add(size=1, location=scale_plan_location(location))
    obj = bpy.context.object
    obj.name = name
    obj.dimensions = scale_plan_dimensions(dimensions)
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if mat:
        obj.data.materials.append(mat)
    return obj


def plane(name, vertices, mat, uv_repeat=(1, 1)):
    mesh = bpy.data.meshes.new(f"{name} Mesh")
    mesh.from_pydata([scale_plan_vertex(vertex) for vertex in vertices], [], [(0, 1, 2, 3)])
    mesh.update()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    obj.data.materials.append(mat)

    uv_layer = mesh.uv_layers.new(name="UVMap")
    for loop, uv in zip(uv_layer.data, ((0, 0), (uv_repeat[0], 0), uv_repeat, (0, uv_repeat[1]))):
        loop.uv = uv
    return obj


def add_text(name, text, location, size, mat, rotation=(0, 0, 0)):
    bpy.ops.object.text_add(location=scale_plan_location(location), rotation=rotation)
    obj = bpy.context.object
    obj.name = name
    obj.data.body = text
    obj.data.align_x = "CENTER"
    obj.data.align_y = "CENTER"
    obj.data.size = size
    obj.data.extrude = 0.006
    obj.data.materials.append(mat)
    return obj


def look_at(obj, target):
    direction = Vector(target) - obj.location
    obj.rotation_euler = direction.to_track_quat("-Z", "Y").to_euler()


def add_window(name, x, y, z, width=0.9, height=0.8, outward=-1):
    frame = 0.075
    depth = 0.065
    cube(f"{name} Glass", (x, y + outward * 0.012, z), (width + 0.04, 0.035, height + 0.04), glass_mat)
    cube(f"{name} Left Frame", (x - width / 2 - frame / 2, y, z), (frame, depth, height + frame * 2), trim_mat)
    cube(f"{name} Right Frame", (x + width / 2 + frame / 2, y, z), (frame, depth, height + frame * 2), trim_mat)
    cube(f"{name} Top Frame", (x, y, z + height / 2 + frame / 2), (width + frame * 2, depth, frame), trim_mat)
    cube(f"{name} Bottom Frame", (x, y, z - height / 2 - frame / 2), (width + frame * 2, depth, frame), trim_mat)
    cube(f"{name} Meeting Rail", (x, y + outward * 0.02, z), (width, depth, 0.045), trim_mat)
    cube(f"{name} Center Muntin", (x, y + outward * 0.025, z), (0.035, depth, height * 0.9), trim_mat)


def add_outside_window_views():
    front_view_y = FRONT_Y - 5.8
    back_view_y = BACK_Y + 2.15
    facade_width = 5.1
    facade_center_x = -3.2
    facade_height = 3.25
    facade_z = 2.3

    cube("Front Exterior View Sky", (LEFT_CENTER_X, front_view_y - 0.35, 3.45), (LEFT_WIDTH + 4.0, 0.05, 3.4), sky_mat)
    cube("Front Exterior View Road", (LEFT_CENTER_X, front_view_y + 0.08, 0.18), (LEFT_WIDTH + 4.0, 0.06, 0.36), road_mat)
    cube("Front Exterior View Pavement", (LEFT_CENTER_X, front_view_y + 0.04, 0.55), (LEFT_WIDTH + 4.0, 0.06, 0.38), plinth_mat)
    cube("Front Exterior View Opposite Brick Facade", (facade_center_x, front_view_y, facade_z), (facade_width, 0.06, facade_height), opposite_brick_mat)
    cube("Front Exterior View Opposite Plinth", (facade_center_x, front_view_y - 0.04, 0.55), (facade_width + 0.15, 0.08, 0.38), plinth_mat)
    cube("Front Exterior View Opposite Roof Edge", (facade_center_x, front_view_y - 0.06, 4.05), (facade_width + 0.35, 0.14, 0.22), roof_mat)

    mortar_left = facade_center_x - facade_width / 2
    mortar_right = facade_center_x + facade_width / 2
    for index in range(12):
        z = 0.82 + index * 0.25
        cube(f"Front Exterior View Mortar Course {index + 1}", (facade_center_x, front_view_y - 0.04, z), (facade_width, 0.025, 0.018), mortar_mat)
    for index in range(8):
        x = mortar_left + 0.36 + index * 0.62
        cube(f"Front Exterior View Mortar Joint {index + 1}", (x, front_view_y - 0.045, 2.28), (0.018, 0.025, 2.85), mortar_mat)

    for index, x in enumerate((-4.65, -3.2, -1.75)):
        cube(f"Front Exterior View Opposite Window {index + 1} Glass", (x, front_view_y - 0.08, 1.9), (0.68, 0.035, 0.68), distant_glass_mat)
        cube(f"Front Exterior View Opposite Window {index + 1} Frame Top", (x, front_view_y - 0.1, 2.27), (0.82, 0.04, 0.055), trim_mat)
        cube(f"Front Exterior View Opposite Window {index + 1} Frame Bottom", (x, front_view_y - 0.1, 1.53), (0.82, 0.04, 0.055), trim_mat)
        cube(f"Front Exterior View Opposite Window {index + 1} Frame Left", (x - 0.39, front_view_y - 0.1, 1.9), (0.055, 0.04, 0.74), trim_mat)
        cube(f"Front Exterior View Opposite Window {index + 1} Frame Right", (x + 0.39, front_view_y - 0.1, 1.9), (0.055, 0.04, 0.74), trim_mat)
        cube(f"Front Exterior View Opposite Upper Window {index + 1} Glass", (x, front_view_y - 0.08, 3.18), (0.68, 0.035, 0.68), distant_glass_mat)
        cube(f"Front Exterior View Opposite Upper Window {index + 1} Frame", (x, front_view_y - 0.1, 3.18), (0.82, 0.04, 0.82), trim_mat)

    cube("Back Exterior View Sky", (LEFT_CENTER_X, back_view_y + 0.05, 3.45), (LEFT_WIDTH + 1.4, 0.05, 3.1), sky_mat)
    cube("Back Exterior View Garden", (LEFT_CENTER_X, back_view_y, 0.48), (LEFT_WIDTH + 1.4, 0.08, 0.96), garden_mat)
    cube("Back Exterior View Fence", (LEFT_CENTER_X, back_view_y + 0.03, 1.15), (LEFT_WIDTH + 1.4, 0.08, 0.65), fence_mat)


def add_door(name, x, y, outward=-1):
    door_width = 1.16
    door_height = 2.2
    door_depth = 0.075
    inside = -outward
    door_y = y + inside * 0.035
    panel_y = y + inside * 0.085
    outside_panel_y = y + outward * 0.085

    cube(f"{name} Aperture Shadow", (x, y, door_height / 2), (door_width + 0.08, 0.035, door_height + 0.06), cutaway_mat)
    cube(f"{name} Door", (x, door_y, door_height / 2), (door_width, door_depth, door_height), door_mat)
    for side_name, face_y in (("Inside", panel_y), ("Outside", outside_panel_y)):
        cube(f"{name} {side_name} Upper Rail", (x, face_y, 1.78), (0.78, 0.026, 0.08), door_panel_mat)
        cube(f"{name} {side_name} Middle Rail", (x, face_y, 1.2), (0.78, 0.026, 0.07), door_panel_mat)
        cube(f"{name} {side_name} Lower Rail", (x, face_y, 0.54), (0.78, 0.026, 0.08), door_panel_mat)
        cube(f"{name} {side_name} Left Stile", (x - 0.39, face_y, 1.16), (0.07, 0.026, 1.34), door_panel_mat)
        cube(f"{name} {side_name} Right Stile", (x + 0.39, face_y, 1.16), (0.07, 0.026, 1.34), door_panel_mat)
        cube(f"{name} {side_name} Top Panel", (x, face_y, 1.49), (0.58, 0.018, 0.44), door_panel_mat)
        cube(f"{name} {side_name} Bottom Panel", (x, face_y, 0.84), (0.58, 0.018, 0.4), door_panel_mat)

    cube(f"{name} Inside Handle", (x + 0.42, panel_y + inside * 0.025, 1.03), (0.055, 0.035, 0.08), brass_mat)
    cube(f"{name} Outside Handle", (x - 0.42, outside_panel_y + outward * 0.025, 1.03), (0.055, 0.035, 0.08), brass_mat)
    cube(f"{name} Brass Letter Plate", (x, outside_panel_y + outward * 0.028, 0.78), (0.42, 0.022, 0.11), brass_mat)


def add_box_furniture(name, x, y, z, w, d, h, mat):
    return cube(name, (x, y, z + h / 2), (w, d, h), mat)


def add_table(name, x, y):
    cube(f"{name} Tabletop", (x, y, 0.78), (1.15, 0.8, 0.08), table_mat)
    for dx in (-0.45, 0.45):
        for dy in (-0.3, 0.3):
            cube(f"{name} Leg {dx} {dy}", (x + dx, y + dy, 0.38), (0.06, 0.06, 0.72), dark_wood_mat)
    for index, (dx, dy) in enumerate(((0, -0.62), (0, 0.62), (-0.78, 0), (0.78, 0))):
        cube(f"{name} Chair {index + 1} Seat", (x + dx, y + dy, 0.48), (0.38, 0.32, 0.08), chair_mat)
        cube(f"{name} Chair {index + 1} Back", (x + dx, y + dy + (0.16 if dy < 0 else -0.16), 0.82), (0.38, 0.06, 0.58), chair_mat)


def add_bed(name, x, y, z_floor, rotation=False):
    dims = (1.35, 1.95, 0.32) if not rotation else (1.95, 1.35, 0.32)
    cube(f"{name} Base", (x, y, z_floor + 0.27), dims, bed_base_mat)
    cube(f"{name} Mattress", (x, y, z_floor + 0.48), (dims[0] * 0.96, dims[1] * 0.96, 0.22), bed_mat)
    pillow_y = y - dims[1] * 0.32 if not rotation else y
    pillow_x = x if not rotation else x - dims[0] * 0.32
    cube(f"{name} Pillow", (pillow_x, pillow_y, z_floor + 0.66), (0.7, 0.26, 0.12), pillow_mat)


def add_stairs():
    step_count = 14
    rise = UPPER_FLOOR_Z / step_count
    stair_x = -5.45
    for i in range(step_count):
        y = -2.45 + i * 0.24
        z = 0.04 + i * rise
        cube(f"Left Stair Tread {i + 1}", (stair_x, y, z), (0.96, 0.34, 0.08), stair_mat)
    cube("Left Stair Handrail", (-6.05, -0.9, 1.42), (0.06, 3.45, 0.08), dark_wood_mat)
    stair_run = 3.42
    ramp_length = (stair_run ** 2 + UPPER_FLOOR_Z ** 2) ** 0.5
    ramp = cube("Stair Walk Ramp Collision", (stair_x, -0.74, UPPER_FLOOR_Z / 2), (1.55, ramp_length, 0.08), invisible_collision_mat)
    ramp.rotation_euler[0] = atan2(UPPER_FLOOR_Z, stair_run)
    cube("First Floor Stair Landing", (stair_x, 1.05, UPPER_FLOOR_Z), (1.6, 0.9, 0.1), upper_floor_mat)
    cube("Stairwell Left Guard Rail", (-6.05, -0.74, UPPER_FLOOR_Z + 0.42), (0.06, 3.45, 0.08), dark_wood_mat)
    cube("Stairwell Back Guard Rail", (stair_x, 1.05, UPPER_FLOOR_Z + 0.42), (1.6, 0.08, 0.08), dark_wood_mat)


def add_ground_floor_plan():
    wall_h = 2.35
    wall_z = wall_h / 2
    wall_t = 0.1
    label_z = 0.115

    # Lightweight floor colour blocks make the room layout readable before furniture returns.
    cube("Ground Floor Zone Entry Hall", (-4.9, -2.05, 0.095), (1.65, 3.85, 0.025), hall_floor_mat)
    cube("Ground Floor Zone Stair Hall", (-5.45, -0.1, 0.1), (1.55, 3.1, 0.025), stair_zone_mat)
    cube("Ground Floor Zone Front Room", (-1.95, -2.4, 0.105), (3.65, 3.0, 0.025), living_floor_mat)
    cube("Ground Floor Zone Kitchen Dining", (-1.95, 1.78, 0.105), (3.65, 4.15, 0.025), kitchen_floor_mat)

    # Approved internal plan: one central wall with one opening, meeting a full-width cross wall.
    central_x = -3.9
    central_opening_front = -2.95
    central_opening_back = -2.4
    cross_y = 1.5
    cube(
        "Ground Floor Central Wall Front Segment",
        (central_x, (-3.95 + central_opening_front) / 2, wall_z),
        (wall_t, central_opening_front - -3.95, wall_h),
        interior_wall_mat,
    )
    cube(
        "Ground Floor Central Wall Back Segment",
        (central_x, (central_opening_back + cross_y) / 2, wall_z),
        (wall_t, cross_y - central_opening_back, wall_h),
        interior_wall_mat,
    )
    cube(
        "Ground Floor Stair Corridor Wall",
        (-4.65, (-2.45 + cross_y) / 2, wall_z),
        (0.24, cross_y - -2.45, wall_h),
        interior_wall_mat,
    )
    cube(
        "Ground Floor Stair Corridor Wall Kitchen Face",
        (-4.52, (-2.45 + cross_y) / 2, wall_z),
        (0.06, cross_y - -2.45, wall_h),
        interior_wall_mat,
    )

    cross_opening_left = (-4.5, -3.95)
    cross_opening_right = (-2.6, -1.7)
    cross_wall_left = -6.4
    cross_wall_right = 0
    cube("Ground Floor Cross Wall Left Segment", ((cross_wall_left + cross_opening_left[0]) / 2, cross_y, wall_z), (cross_opening_left[0] - cross_wall_left, wall_t, wall_h), interior_wall_mat)
    cube("Ground Floor Cross Wall Middle Segment", ((cross_opening_left[1] + cross_opening_right[0]) / 2, cross_y, wall_z), (cross_opening_right[0] - cross_opening_left[1], wall_t, wall_h), interior_wall_mat)
    cube("Ground Floor Cross Wall Right Segment", ((cross_opening_right[1] + cross_wall_right) / 2, cross_y, wall_z), (cross_wall_right - cross_opening_right[1], wall_t, wall_h), interior_wall_mat)

    # Door markers are visual only: they show where openings are meant to be.
    cube("Ground Floor Door Marker Central Wall Opening", (central_x, (central_opening_front + central_opening_back) / 2, 0.06), (0.12, central_opening_back - central_opening_front, 0.035), door_marker_mat)
    cube("Ground Floor Door Marker Cross Wall Left", ((cross_opening_left[0] + cross_opening_left[1]) / 2, cross_y, 0.06), (cross_opening_left[1] - cross_opening_left[0], 0.12, 0.035), door_marker_mat)
    cube("Ground Floor Door Marker Cross Wall Right", ((cross_opening_right[0] + cross_opening_right[1]) / 2, cross_y, 0.06), (cross_opening_right[1] - cross_opening_right[0], 0.12, 0.035), door_marker_mat)
    cube("Ground Floor Door Marker Front Door Swing", (-4.75, -3.78, 0.06), (1.1, 0.12, 0.035), door_marker_mat)

    add_text("Ground Floor Label Entry Hall", "ENTRY HALL", (-4.95, -2.35, label_z), 0.18, label_mat)
    add_text("Ground Floor Label Stairs", "STAIRS", (-5.48, -0.45, label_z), 0.18, label_mat)
    add_text("Ground Floor Label Front Room", "FRONT ROOM", (-1.95, -2.25, label_z), 0.2, label_mat)
    add_text("Ground Floor Label Kitchen Dining", "KITCHEN / DINING", (-1.95, 1.75, label_z), 0.2, label_mat)


brick_base_mat = material("Interior Semi Brick Base", (0.67, 0.34, 0.24, 1), roughness=0.82)
brick_mat = image_material("Interior Semi Brick Texture", BRICK_TEXTURE, (0.67, 0.34, 0.24, 1), roughness=0.86)
roof_mat = material("Interior Semi Dark Slate Roof", (0.12, 0.13, 0.13, 1), roughness=0.75)
plinth_mat = material("Interior Semi Concrete Plinth", (0.55, 0.55, 0.51, 1), roughness=0.78)
floor_mat = material("Warm Timber Floorboards", (0.56, 0.36, 0.19, 1), roughness=0.72)
hall_floor_mat = material("Ground Floor Hall Zone Wash", (0.58, 0.68, 0.62, 1), roughness=0.8, alpha=0.38)
stair_zone_mat = material("Ground Floor Stair Zone Wash", (0.64, 0.58, 0.72, 1), roughness=0.8, alpha=0.34)
living_floor_mat = material("Ground Floor Front Room Zone Wash", (0.68, 0.56, 0.50, 1), roughness=0.8, alpha=0.32)
kitchen_floor_mat = material("Ground Floor Kitchen Dining Zone Wash", (0.56, 0.66, 0.72, 1), roughness=0.8, alpha=0.32)
door_marker_mat = material("Ground Floor Door Opening Markers", (0.95, 0.46, 0.12, 1), roughness=0.6)
upper_floor_mat = material("Pale Bedroom Floor", (0.68, 0.59, 0.49, 1), roughness=0.8)
tile_floor_mat = material("Bathroom Tile Floor", (0.74, 0.78, 0.82, 1), roughness=0.7)
interior_wall_mat = material("Soft Plaster Interior Walls", (0.86, 0.83, 0.76, 1), roughness=0.88)
party_wall_mat = material("Exposed Party Wall", (0.48, 0.47, 0.44, 1), roughness=0.9)
cutaway_mat = material("Cutaway Edge Highlight", (0.05, 0.05, 0.05, 1), roughness=0.75)
trim_mat = material("Interior Semi Warm White Trim", (0.86, 0.84, 0.76, 1), roughness=0.54)
glass_mat = material("Interior Semi Window Glass", (0.48, 0.68, 0.82, 1), roughness=0.18, alpha=0.28)
invisible_collision_mat = material("Invisible Collision Surface", (0.2, 0.7, 1.0, 1), roughness=0.5, alpha=0.0)
door_mat = material("Interior Semi Dark Red Door", (0.42, 0.02, 0.015, 1), roughness=0.58)
door_panel_mat = material("Raised Door Panels", (0.3, 0.015, 0.012, 1), roughness=0.62)
brass_mat = material("Brass Details", (0.88, 0.62, 0.22, 1), roughness=0.34, metallic=0.6)
sky_mat = material("Exterior View Soft Sky", (0.55, 0.68, 0.78, 1), roughness=0.95)
opposite_brick_mat = material("Exterior View Opposite Brick Wash", (0.56, 0.30, 0.26, 1), roughness=0.88)
mortar_mat = material("Exterior View Mortar Lines", (0.50, 0.55, 0.54, 1), roughness=0.9)
garden_mat = material("Exterior View Garden Green", (0.26, 0.48, 0.18, 1), roughness=0.9)
fence_mat = material("Exterior View Garden Fence", (0.30, 0.42, 0.22, 1), roughness=0.86)
road_mat = material("Exterior View Road Grey", (0.19, 0.19, 0.18, 1), roughness=0.94)
distant_glass_mat = material("Exterior View Distant Glass", (0.50, 0.66, 0.72, 1), roughness=0.42, alpha=0.72)
kitchen_mat = material("Green Kitchen Cabinets", (0.12, 0.62, 0.28, 1), roughness=0.6)
counter_mat = material("Light Kitchen Counter", (0.92, 0.9, 0.82, 1), roughness=0.54)
appliance_mat = material("Appliance White", (0.9, 0.9, 0.86, 1), roughness=0.42)
sofa_mat = material("Deep Red Sofa", (0.55, 0.02, 0.08, 1), roughness=0.68)
rug_mat = material("Muted Living Rug", (0.28, 0.31, 0.74, 1), roughness=0.8)
table_mat = material("Yellow Dining Table", (0.95, 0.84, 0.04, 1), roughness=0.58)
chair_mat = material("Yellow Dining Chairs", (0.98, 0.88, 0.05, 1), roughness=0.62)
dark_wood_mat = material("Dark Wood", (0.32, 0.19, 0.11, 1), roughness=0.7)
stair_mat = material("Stair Treads", (0.48, 0.3, 0.16, 1), roughness=0.68)
bed_base_mat = material("Bed Base Blue", (0.42, 0.56, 0.74, 1), roughness=0.72)
bed_mat = material("Bed Linen Blue", (0.51, 0.64, 0.8, 1), roughness=0.86)
pillow_mat = material("Pillow White", (0.92, 0.9, 0.86, 1), roughness=0.8)
bath_mat = material("Bathroom Porcelain", (0.96, 0.94, 0.88, 1), roughness=0.5)
label_mat = material("Plan Label Blue", (0.05, 0.58, 0.86, 1), roughness=0.55)

BODY_WIDTH = 12.8
BODY_DEPTH = 8.2
LEFT_X_MIN = -6.4
LEFT_X_MAX = 0.0
FRONT_Y = -4.1
BACK_Y = 4.1
WALL = 0.12
GROUND_FLOOR_TOP = 2.55
UPPER_FLOOR_Z = 2.62
BODY_HEIGHT = 5.0
LEFT_CENTER_X = (LEFT_X_MIN + LEFT_X_MAX) / 2
LEFT_WIDTH = LEFT_X_MAX - LEFT_X_MIN


def add_windowed_y_wall(name, y, outward, openings, mat):
    x_edges = [LEFT_X_MIN, LEFT_X_MAX]
    z_edges = [0, BODY_HEIGHT]
    for opening in openings:
        x_edges.extend((opening["x"] - opening["width"] / 2, opening["x"] + opening["width"] / 2))
        z_edges.extend((opening["bottom"], opening["top"]))

    x_edges = sorted(set(max(LEFT_X_MIN, min(LEFT_X_MAX, round(edge, 4))) for edge in x_edges))
    z_edges = sorted(set(max(0, min(BODY_HEIGHT, round(edge, 4))) for edge in z_edges))

    for xi in range(len(x_edges) - 1):
        x0, x1 = x_edges[xi], x_edges[xi + 1]
        if x1 <= x0:
            continue
        for zi in range(len(z_edges) - 1):
            z0, z1 = z_edges[zi], z_edges[zi + 1]
            if z1 <= z0:
                continue

            cx = (x0 + x1) / 2
            cz = (z0 + z1) / 2
            inside_opening = any(
                opening["x"] - opening["width"] / 2 < cx < opening["x"] + opening["width"] / 2
                and opening["bottom"] < cz < opening["top"]
                for opening in openings
            )
            if inside_opening:
                continue

            cube(f"{name} Wall Panel {xi}-{zi}", (cx, y, cz), (x1 - x0, WALL, z1 - z0), mat)

    trim_depth = WALL + 0.035
    for opening in openings:
        x = opening["x"]
        width = opening["width"]
        bottom = opening["bottom"]
        top = opening["top"]
        height = top - bottom
        z_mid = (bottom + top) / 2
        trim_y = y + outward * 0.035
        cube(f"{name} {opening['label']} Left Reveal", (x - width / 2, trim_y, z_mid), (0.08, trim_depth, height), trim_mat)
        cube(f"{name} {opening['label']} Right Reveal", (x + width / 2, trim_y, z_mid), (0.08, trim_depth, height), trim_mat)
        cube(f"{name} {opening['label']} Head Reveal", (x, trim_y, top), (width + 0.08, trim_depth, 0.08), trim_mat)
        if bottom > 0.05:
            cube(f"{name} {opening['label']} Sill Reveal", (x, trim_y, bottom), (width + 0.08, trim_depth, 0.08), trim_mat)


# Closed interior shell for the separate indoor map.
cube("Left Interior Ground Floor Slab", (LEFT_CENTER_X, 0, 0.04), (LEFT_WIDTH, BODY_DEPTH, 0.08), floor_mat)
cube("Left Interior Upper Floor Main Slab Right", (-2.32, 0, UPPER_FLOOR_Z), (4.64, BODY_DEPTH, 0.1), upper_floor_mat)
cube("Left Interior Upper Floor Left Edge Slab", (-6.36, 0, UPPER_FLOOR_Z), (0.08, BODY_DEPTH, 0.1), upper_floor_mat)
cube("Left Interior Upper Floor Front Of Stairs Slab", (-5.35, -2.95, UPPER_FLOOR_Z), (2.02, 2.3, 0.1), upper_floor_mat)
cube("Left Interior Upper Floor Rear Landing Slab", (-5.35, 2.6, UPPER_FLOOR_Z), (2.02, 2.9, 0.1), upper_floor_mat)
cube("Visible Stairwell Opening Trim Left", (-6.32, -0.72, UPPER_FLOOR_Z + 0.08), (0.06, 3.55, 0.16), cutaway_mat)
cube("Visible Stairwell Opening Trim Right", (-4.38, -0.72, UPPER_FLOOR_Z + 0.08), (0.06, 3.55, 0.16), cutaway_mat)
cube("Visible Stairwell Opening Trim Front", (-5.35, -2.5, UPPER_FLOOR_Z + 0.08), (1.94, 0.08, 0.16), cutaway_mat)
cube("Visible Stairwell Opening Trim Back", (-5.35, 1.05, UPPER_FLOOR_Z + 0.08), (1.94, 0.08, 0.16), cutaway_mat)
cube("Interior Party Wall", (0, 0, BODY_HEIGHT / 2), (0.16, BODY_DEPTH, BODY_HEIGHT), party_wall_mat)
cube("Interior Left Exterior Wall", (LEFT_X_MIN, 0, BODY_HEIGHT / 2), (WALL, BODY_DEPTH, BODY_HEIGHT), interior_wall_mat)
front_openings = [
    {"label": "Front Door", "x": -4.75, "width": 1.12, "bottom": 0.0, "top": 2.18},
    {"label": "Front Ground Window", "x": -2.15, "width": 1.36, "bottom": 1.08, "top": 2.18},
    {"label": "Front Upper Window Left", "x": -4.75, "width": 1.36, "bottom": 3.22, "top": 4.34},
    {"label": "Front Upper Window Right", "x": -2.15, "width": 1.36, "bottom": 3.22, "top": 4.34},
]
back_openings = [
    {"label": "Back Lower Window Left", "x": -4.75, "width": 1.36, "bottom": 1.08, "top": 2.18},
    {"label": "Back Lower Window Right", "x": -2.15, "width": 1.36, "bottom": 1.08, "top": 2.18},
    {"label": "Back Upper Window Left", "x": -4.75, "width": 1.36, "bottom": 3.22, "top": 4.34},
    {"label": "Back Upper Window Right", "x": -2.15, "width": 1.36, "bottom": 3.22, "top": 4.34},
]
add_windowed_y_wall("Interior Front Exterior", FRONT_Y, -1, front_openings, interior_wall_mat)
add_windowed_y_wall("Interior Back Exterior", BACK_Y, 1, back_openings, interior_wall_mat)

cube("Interior Smooth Collision Front Wall", (LEFT_CENTER_X, FRONT_Y, BODY_HEIGHT / 2), (LEFT_WIDTH, 0.18, BODY_HEIGHT), invisible_collision_mat)
cube("Interior Smooth Collision Back Wall", (LEFT_CENTER_X, BACK_Y, BODY_HEIGHT / 2), (LEFT_WIDTH, 0.18, BODY_HEIGHT), invisible_collision_mat)
cube("Interior Smooth Collision Left Wall", (LEFT_X_MIN, 0, BODY_HEIGHT / 2), (0.18, BODY_DEPTH, BODY_HEIGHT), invisible_collision_mat)
cube("Interior Smooth Collision Party Wall", (LEFT_X_MAX, 0, BODY_HEIGHT / 2), (0.18, BODY_DEPTH, BODY_HEIGHT), invisible_collision_mat)

for wall_name, y, openings in (("Front", FRONT_Y, front_openings), ("Back", BACK_Y, back_openings)):
    for index, opening in enumerate(openings):
        if "Door" in opening["label"]:
            continue
        z_mid = (opening["bottom"] + opening["top"]) / 2
        height = opening["top"] - opening["bottom"]
        cube(
            f"{wall_name} Aperture Blocker {index + 1}",
            (opening["x"], y, z_mid),
            (opening["width"] * 0.94, 0.08, height * 0.94),
            invisible_collision_mat,
        )

cube("Interior Ceiling Plane", (LEFT_CENTER_X, 0, BODY_HEIGHT + 0.03), (LEFT_WIDTH, BODY_DEPTH, 0.08), interior_wall_mat)
front_door_x = front_openings[0]["x"]
front_door_gap = front_openings[0]["width"] + 0.34
left_plinth_width = (front_door_x - front_door_gap / 2) - LEFT_X_MIN
right_plinth_width = LEFT_X_MAX - (front_door_x + front_door_gap / 2)
cube("Front Plinth Left Of Door", (LEFT_X_MIN + left_plinth_width / 2, FRONT_Y - 0.075, 0.21), (left_plinth_width, 0.13, 0.42), plinth_mat)
cube("Front Plinth Right Of Door", (front_door_x + front_door_gap / 2 + right_plinth_width / 2, FRONT_Y - 0.075, 0.21), (right_plinth_width, 0.13, 0.42), plinth_mat)
cube("Front Door Low Threshold", (front_door_x, FRONT_Y - 0.075, 0.055), (front_door_gap, 0.22, 0.11), plinth_mat)
cube("Back Plinth", (LEFT_CENTER_X, BACK_Y + 0.075, 0.21), (LEFT_WIDTH, 0.13, 0.42), plinth_mat)
cube("Left Side Plinth", (LEFT_X_MIN - 0.02, 0, 0.21), (0.13, BODY_DEPTH, 0.42), plinth_mat)

# Interior-facing doors and windows for the separate house map.
add_door("Left Front", -4.75, FRONT_Y, outward=-1)
for opening in front_openings:
    if "Window" not in opening["label"]:
        continue
    add_window(
        opening["label"],
        opening["x"],
        FRONT_Y - 0.075,
        (opening["bottom"] + opening["top"]) / 2,
        width=opening["width"],
        height=opening["top"] - opening["bottom"],
        outward=-1,
    )
for opening in back_openings:
    add_window(
        opening["label"],
        opening["x"],
        BACK_Y + 0.075,
        (opening["bottom"] + opening["top"]) / 2,
        width=opening["width"],
        height=opening["top"] - opening["bottom"],
        outward=1,
    )
add_outside_window_views()

# Downstairs room layout is back, still sparse while the walking route is tuned.
add_ground_floor_plan()
add_stairs()

# Upper floor rooms: landing, two bedrooms, bathroom/lavatory.
cube("Upper Landing Wall", (-1.55, -2.3, 3.72), (0.09, 2.8, 2.2), interior_wall_mat)
cube("Upper Bathroom Wall", (-3.55, -0.8, 3.72), (4.9, 0.09, 2.2), interior_wall_mat)
cube("Upper Bedroom Divider", (-3.3, 1.45, 3.72), (0.09, 5.1, 2.2), interior_wall_mat)
cube("Interior Smooth Collision Upper Landing Wall", (-1.55, -2.3, 3.72), (0.16, 2.8, 2.2), invisible_collision_mat)
cube("Interior Smooth Collision Upper Bathroom Wall", (-3.55, -0.8, 3.72), (4.9, 0.16, 2.2), invisible_collision_mat)
cube("Interior Smooth Collision Upper Bedroom Divider", (-3.3, 1.45, 3.72), (0.16, 5.1, 2.2), invisible_collision_mat)
cube("Upper Bathroom Floor Tiles", (-3.85, -2.35, UPPER_FLOOR_Z + 0.06), (4.45, 2.65, 0.035), tile_floor_mat)

# Small section labels on cutaway edges make the imported GLB understandable from outside.

bpy.ops.object.light_add(type="SUN", location=(0, -8, 9))
sun = bpy.context.object
sun.name = "Interior Semi Sun"
sun.data.energy = 4.2

bpy.ops.object.light_add(type="AREA", location=(-3.2, 0, 5.1))
area = bpy.context.object
area.name = "Interior Softbox"
area.data.energy = 350
area.data.size = 5.2

bpy.ops.object.camera_add(location=(-8.2, -7.0, 7.8))
camera = bpy.context.object
camera.name = "Interior Cutaway Preview Camera"
look_at(camera, (-3.2, 0.0, 2.5))
camera.data.type = "ORTHO"
camera.data.ortho_scale = 9.2
bpy.context.scene.camera = camera
bpy.context.scene.render.engine = "BLENDER_EEVEE_NEXT"

bpy.ops.wm.save_as_mainfile(filepath=str(BLEND_TARGET))
bpy.ops.export_scene.gltf(filepath=str(GLB_TARGET), export_format="GLB", export_apply=True)
bpy.ops.export_scene.gltf(filepath=str(PUBLIC_TARGET), export_format="GLB", export_apply=True)

print(f"Saved {BLEND_TARGET}")
print(f"Exported {GLB_TARGET}")
print(f"Exported {PUBLIC_TARGET}")
