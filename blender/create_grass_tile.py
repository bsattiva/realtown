import math
import random
from array import array
from pathlib import Path

import bpy

ROOT = Path(r"C:\Users\Maxim.Karpov\projects\real-world\newest-real")
TEXTURE_PATH = ROOT / "grass_tile.png"
BLEND_PATH = ROOT / "blender" / "grass_texture_tile.blend"
PREVIEW_PATH = ROOT / "blender" / "grass_tile_preview.png"

SIZE = 768
random.seed(42)


def periodic_noise(x, y):
    value = 0.0
    layers = [
        (1, 0.55, 0.1, 1.9),
        (2, 0.28, 1.7, 0.4),
        (4, 0.14, 2.8, 2.2),
        (8, 0.07, 0.6, 1.2),
    ]

    for frequency, amplitude, phase_x, phase_y in layers:
        tau = math.tau
        value += amplitude * math.sin(tau * frequency * x + phase_x)
        value += amplitude * math.sin(tau * frequency * y + phase_y)
        value += amplitude * 0.5 * math.sin(tau * frequency * (x + y) + phase_x + phase_y)

    return value


def clamp(value):
    return max(0.0, min(1.0, value))


pixels = array("f", [0.0]) * (SIZE * SIZE * 4)

for py in range(SIZE):
    y = py / SIZE
    for px in range(SIZE):
        x = px / SIZE
        n = periodic_noise(x, y)
        fine = math.sin(math.tau * 36 * x + 18 * math.sin(math.tau * y)) * 0.035
        shade = n * 0.08 + fine

        r = clamp(0.16 + shade * 0.55)
        g = clamp(0.34 + shade * 0.85)
        b = clamp(0.10 + shade * 0.35)

        idx = (py * SIZE + px) * 4
        pixels[idx] = r
        pixels[idx + 1] = g
        pixels[idx + 2] = b
        pixels[idx + 3] = 1.0


for _ in range(5200):
    cx = random.randrange(SIZE)
    cy = random.randrange(SIZE)
    angle = random.uniform(0, math.tau)
    length = random.randint(7, 24)
    brightness = random.uniform(-0.07, 0.11)
    green_boost = random.uniform(0.02, 0.12)

    for step in range(length):
        t = step / max(1, length - 1)
        curve = math.sin(t * math.pi) * random.uniform(-0.7, 0.7)
        x = int(round(cx + math.cos(angle) * step - math.sin(angle) * curve)) % SIZE
        y = int(round(cy + math.sin(angle) * step + math.cos(angle) * curve)) % SIZE

        for ox, oy, weight in ((0, 0, 1.0), (1, 0, 0.35), (-1, 0, 0.35), (0, 1, 0.25), (0, -1, 0.25)):
            tx = (x + ox) % SIZE
            ty = (y + oy) % SIZE
            idx = (ty * SIZE + tx) * 4
            pixels[idx] = clamp(pixels[idx] + brightness * weight)
            pixels[idx + 1] = clamp(pixels[idx + 1] + (brightness + green_boost) * weight)
            pixels[idx + 2] = clamp(pixels[idx + 2] + brightness * 0.45 * weight)


bpy.ops.object.select_all(action="SELECT")
bpy.ops.object.delete()

image = bpy.data.images.new("Procedural Grass Tile", SIZE, SIZE, alpha=True)
image.pixels = pixels
image.filepath_raw = str(TEXTURE_PATH)
image.file_format = "PNG"
image.save()
image.pack()

material = bpy.data.materials.new("Tileable Grass")
material.diffuse_color = (0.18, 0.36, 0.11, 1)
material.use_nodes = True

nodes = material.node_tree.nodes
links = material.node_tree.links
bsdf = nodes["Principled BSDF"]
bsdf.inputs["Roughness"].default_value = 0.92

tex = nodes.new(type="ShaderNodeTexImage")
tex.image = image
tex.extension = "REPEAT"

bump = nodes.new(type="ShaderNodeBump")
bump.inputs["Strength"].default_value = 0.08
bump.inputs["Distance"].default_value = 0.035

links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
links.new(tex.outputs["Color"], bump.inputs["Height"])
links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])

blade_dark = bpy.data.materials.new("Grass Blade Dark")
blade_dark.diffuse_color = (0.13, 0.34, 0.08, 1)
blade_dark.use_nodes = True
blade_dark_bsdf = blade_dark.node_tree.nodes["Principled BSDF"]
blade_dark_bsdf.inputs["Base Color"].default_value = (0.13, 0.34, 0.08, 1)
blade_dark_bsdf.inputs["Roughness"].default_value = 0.88
if "Emission Color" in blade_dark_bsdf.inputs:
    blade_dark_bsdf.inputs["Emission Color"].default_value = (0.07, 0.18, 0.04, 1)
if "Emission Strength" in blade_dark_bsdf.inputs:
    blade_dark_bsdf.inputs["Emission Strength"].default_value = 0.12

blade_light = bpy.data.materials.new("Grass Blade Light")
blade_light.diffuse_color = (0.22, 0.50, 0.13, 1)
blade_light.use_nodes = True
blade_light_bsdf = blade_light.node_tree.nodes["Principled BSDF"]
blade_light_bsdf.inputs["Base Color"].default_value = (0.22, 0.50, 0.13, 1)
blade_light_bsdf.inputs["Roughness"].default_value = 0.86
if "Emission Color" in blade_light_bsdf.inputs:
    blade_light_bsdf.inputs["Emission Color"].default_value = (0.10, 0.24, 0.06, 1)
if "Emission Strength" in blade_light_bsdf.inputs:
    blade_light_bsdf.inputs["Emission Strength"].default_value = 0.12

bpy.ops.mesh.primitive_plane_add(size=4, location=(0, 0, 0))
tile = bpy.context.object
tile.name = "Grass Texture Tile"
tile.data.materials.append(material)

blade_vertices = []
blade_faces = []
blade_materials = []
random.seed(84)

grid = 30
cell = 4.0 / grid

for gx in range(grid):
    for gy in range(grid):
        clump_x = -2.0 + (gx + 0.5) * cell + random.uniform(-cell * 0.28, cell * 0.28)
        clump_y = -2.0 + (gy + 0.5) * cell + random.uniform(-cell * 0.28, cell * 0.28)
        blades_in_clump = random.choice((2, 3, 3, 4))

        for _ in range(blades_in_clump):
            angle = random.uniform(0, math.tau)
            height = random.uniform(0.12, 0.28)
            base_width = random.uniform(0.012, 0.024)
            tip_width = base_width * random.uniform(0.25, 0.45)
            lean_distance = random.uniform(0.012, 0.055)
            bend = random.uniform(-0.025, 0.025)

            root_x = clump_x + random.uniform(-cell * 0.18, cell * 0.18)
            root_y = clump_y + random.uniform(-cell * 0.18, cell * 0.18)

            width_x = math.cos(angle) * base_width
            width_y = math.sin(angle) * base_width
            lean_x = math.cos(angle + math.pi / 2) * lean_distance
            lean_y = math.sin(angle + math.pi / 2) * lean_distance
            bend_x = math.cos(angle) * bend
            bend_y = math.sin(angle) * bend

            base = len(blade_vertices)
            blade_vertices.extend([
                (root_x - width_x, root_y - width_y, 0.01),
                (root_x + width_x, root_y + width_y, 0.01),
                (root_x + lean_x - width_x * tip_width / base_width + bend_x, root_y + lean_y - width_y * tip_width / base_width + bend_y, height),
                (root_x + lean_x + width_x * tip_width / base_width + bend_x, root_y + lean_y + width_y * tip_width / base_width + bend_y, height),
            ])
            material_index = 1 if random.random() > 0.42 else 0
            blade_faces.append((base, base + 1, base + 3, base + 2))
            blade_faces.append((base + 2, base + 3, base + 1, base))
            blade_materials.append(material_index)
            blade_materials.append(material_index)

mesh = bpy.data.meshes.new("Grass Blade Mesh")
mesh.from_pydata(blade_vertices, [], blade_faces)
mesh.update()

blades = bpy.data.objects.new("Low Poly Grass Blades", mesh)
bpy.context.collection.objects.link(blades)
blades.data.materials.append(blade_dark)
blades.data.materials.append(blade_light)

for idx, polygon in enumerate(blades.data.polygons):
    polygon.material_index = blade_materials[idx]

bpy.ops.object.light_add(type="AREA", location=(0, -2, 4))
light = bpy.context.object
light.name = "Softbox"
light.data.energy = 350
light.data.size = 4

bpy.ops.object.camera_add(location=(0, 0, 5.2), rotation=(0, 0, 0))
camera = bpy.context.object
camera.name = "Top Down Camera"
camera.data.type = "ORTHO"
camera.data.ortho_scale = 4.05
bpy.context.scene.camera = camera

bpy.context.scene.render.engine = "BLENDER_EEVEE_NEXT"
bpy.context.scene.eevee.taa_render_samples = 32
bpy.context.scene.render.resolution_x = 1024
bpy.context.scene.render.resolution_y = 1024
bpy.context.scene.view_settings.view_transform = "Standard"
bpy.context.scene.render.filepath = str(PREVIEW_PATH)

bpy.ops.render.render(write_still=True)

for obj in (camera, light):
    bpy.data.objects.remove(obj, do_unlink=True)

bpy.context.scene.camera = None

for screen in bpy.data.screens:
    for area in screen.areas:
        if area.type != "VIEW_3D":
            continue
        for space in area.spaces:
            if space.type == "VIEW_3D":
                space.shading.type = "MATERIAL"
                space.shading.color_type = "MATERIAL"

bpy.ops.wm.save_as_mainfile(filepath=str(BLEND_PATH))

print(f"Saved grass texture: {TEXTURE_PATH}")
print(f"Saved Blender tile: {BLEND_PATH}")
print(f"Saved preview: {PREVIEW_PATH}")
