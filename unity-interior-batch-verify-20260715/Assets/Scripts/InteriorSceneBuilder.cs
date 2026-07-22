using System.Globalization;
using UnityEngine;

public class InteriorSceneBuilder : MonoBehaviour
{
    private const float WallHeight = 3.0f;
    private const float WallCenterY = WallHeight * 0.5f;
    private const float CeilingY = WallHeight + 0.05f;
    private const float CeilingThickness = 0.12f;
    private const float EntryDoorX = -4.72f;
    private const float EntryDoorZ = -4.02f;
    private const float PlanCenterX = -3.2f;

    [SerializeField] private Material wallMaterial;
    [SerializeField] private Material floorMaterial;
    [SerializeField] private Material doorMaterial;
    [SerializeField] private Material trimMaterial;
    [SerializeField] private Material metalMaterial;

    private void Start()
    {
        if (transform.childCount == 0 && GameObject.Find("Interior Player") == null)
        {
            BuildPrototype();
        }
    }

    public void BuildPrototype()
    {
        EnsureMaterials();
        BuildGroundFloor();
        SpawnPlayer();
    }

    private void EnsureMaterials()
    {
        if (wallMaterial == null)
        {
            wallMaterial = CreateSolidMaterial("Interior Wall Material", new Color(0.82f, 0.80f, 0.72f));
        }

        if (floorMaterial == null)
        {
            floorMaterial = CreateSolidMaterial("Interior Floor Material", new Color(0.56f, 0.42f, 0.28f));
        }

        if (doorMaterial == null)
        {
            doorMaterial = CreateSolidMaterial("Interior Door Material", new Color(0.34f, 0.19f, 0.10f));
        }

        if (trimMaterial == null)
        {
            trimMaterial = CreateSolidMaterial("Interior Door Trim Material", new Color(0.20f, 0.14f, 0.10f));
        }

        if (metalMaterial == null)
        {
            metalMaterial = CreateSolidMaterial("Interior Brass Material", new Color(0.84f, 0.58f, 0.18f));
        }
    }

    private static Material CreateSolidMaterial(string name, Color color)
    {
        Shader shader = Shader.Find("Standard");
        if (shader == null)
        {
            shader = Shader.Find("Universal Render Pipeline/Lit");
        }
        if (shader == null)
        {
            shader = Shader.Find("Unlit/Color");
        }

        var material = new Material(shader);
        material.name = name;
        material.color = color;
        material.SetFloat("_Glossiness", 0.18f);
        return material;
    }

    private void BuildGroundFloor()
    {
        AddBox("Floor", new Vector3(-3.2f, -0.05f, 0f), new Vector3(6.4f, 0.1f, 8.2f), floorMaterial);
        AddBox("Ceiling", new Vector3(-3.2f, CeilingY, 0f), new Vector3(6.4f, CeilingThickness, 8.2f), wallMaterial);

        AddWall("Left exterior wall", -6.4f, 0f, 0.12f, 8.2f);
        AddWall("Party wall", 0f, 0f, 0.12f, 8.2f);
        AddBox("Front wall left", new Vector3(-5.86f, WallCenterY, -4.1f), new Vector3(1.08f, WallHeight, 0.12f), wallMaterial);
        AddBox("Front wall right", new Vector3(-2.1f, WallCenterY, -4.1f), new Vector3(4.2f, WallHeight, 0.12f), wallMaterial);
        AddBox("Back wall", new Vector3(-3.2f, WallCenterY, 4.1f), new Vector3(6.4f, WallHeight, 0.12f), wallMaterial);

        AddWall("Central front wall", -3.9f, -3.48f, 0.12f, 0.94f);
        AddWall("Central back wall", -3.9f, -0.315f, 0.12f, 3.87f);
        AddBox("Cross wall left", new Vector3(-5.53f, WallCenterY, 1.5f), new Vector3(1.74f, WallHeight, 0.12f), wallMaterial);
        AddBox("Cross wall middle", new Vector3(-3.22f, WallCenterY, 1.5f), new Vector3(1.18f, WallHeight, 0.12f), wallMaterial);
        AddBox("Cross wall right", new Vector3(-0.77f, WallCenterY, 1.5f), new Vector3(1.54f, WallHeight, 0.12f), wallMaterial);

        AddWall("Stair corridor wall", -5.51f, -0.39f, 0.30f, 4.18f);

        AddStairRun();
        AddEntryDoor();
    }

    private void AddEntryDoor()
    {
        const float doorX = EntryDoorX;
        const float wallZ = EntryDoorZ;

        AddDecorBox("Inside front door slab", new Vector3(doorX, 1.05f, wallZ), new Vector3(1.02f, 2.1f, 0.035f), doorMaterial);
        AddDecorBox("Inside front door header trim", new Vector3(doorX, 2.16f, wallZ + 0.035f), new Vector3(1.24f, 0.12f, 0.06f), trimMaterial);
        AddDecorBox("Inside front door left trim", new Vector3(doorX - 0.58f, 1.08f, wallZ + 0.035f), new Vector3(0.09f, 2.18f, 0.06f), trimMaterial);
        AddDecorBox("Inside front door right trim", new Vector3(doorX + 0.58f, 1.08f, wallZ + 0.035f), new Vector3(0.09f, 2.18f, 0.06f), trimMaterial);
        AddDecorBox("Inside front door upper panel", new Vector3(doorX, 1.48f, wallZ + 0.055f), new Vector3(0.62f, 0.56f, 0.03f), trimMaterial);
        AddDecorBox("Inside front door lower panel", new Vector3(doorX, 0.64f, wallZ + 0.055f), new Vector3(0.62f, 0.64f, 0.03f), trimMaterial);
        AddDecorBox("Inside front door threshold", new Vector3(doorX, 0.04f, wallZ + 0.09f), new Vector3(1.24f, 0.08f, 0.18f), trimMaterial);

        GameObject handle = GameObject.CreatePrimitive(PrimitiveType.Sphere);
        handle.name = "Inside front door handle";
        handle.transform.SetParent(transform);
        handle.transform.position = new Vector3(MirrorX(doorX + 0.36f), 1.02f, wallZ + 0.09f);
        handle.transform.localScale = new Vector3(0.1f, 0.1f, 0.045f);
        var handleCollider = handle.GetComponent<Collider>();
        if (handleCollider != null)
        {
            DestroyImmediate(handleCollider);
        }
        if (metalMaterial != null)
        {
            handle.GetComponent<MeshRenderer>().material = metalMaterial;
        }
    }

    private void SpawnPlayer()
    {
        GameObject player = new GameObject("Interior Player");
        player.transform.position = GetDebugSpawnPosition(new Vector3(MirrorX(-4.3f), 0.05f, -3.55f));
        player.transform.rotation = Quaternion.Euler(0f, GetDebugFloat("testYaw", 0f), 0f);

        CharacterController controller = player.AddComponent<CharacterController>();
        controller.height = 1.75f;
        controller.radius = 0.22f;
        controller.center = new Vector3(0f, 0.875f, 0f);

        GameObject cameraObject = new GameObject("Camera");
        cameraObject.transform.SetParent(player.transform);
        cameraObject.transform.localPosition = new Vector3(0f, 1.55f, 0f);
        cameraObject.transform.localRotation = Quaternion.Euler(GetDebugFloat("testPitch", 0f), 0f, 0f);

        var camera = cameraObject.AddComponent<Camera>();
        camera.clearFlags = CameraClearFlags.SolidColor;
        camera.backgroundColor = new Color(0.60f, 0.62f, 0.58f);
        camera.nearClipPlane = 0.03f;
        camera.farClipPlane = 60f;
        cameraObject.tag = "MainCamera";

        player.AddComponent<InteriorFirstPersonController>();
    }

    private void AddWall(string name, float x, float z, float width, float depth)
    {
        AddBox(name, new Vector3(x, WallCenterY, z), new Vector3(width, WallHeight, depth), wallMaterial);
    }

    private void AddStairRun()
    {
        const int stepCount = 11;
        const float startZ = -2.25f;
        const float stepDepth = 0.34f;
        const float stepRise = 0.18f;

        for (int i = 0; i < stepCount; i++)
        {
            float z = startZ + i * stepDepth;
            float y = 0.12f + i * stepRise;
            AddDecorBox($"Stair tread {i + 1}", new Vector3(-5.86f, y, z), new Vector3(0.82f, 0.08f, 0.36f), floorMaterial);
            AddDecorBox($"Stair riser {i + 1}", new Vector3(-5.86f, y - 0.08f, z - stepDepth * 0.5f), new Vector3(0.82f, 0.16f, 0.05f), trimMaterial);
        }
    }

    private void AddBox(string name, Vector3 position, Vector3 scale, Material material)
    {
        GameObject box = GameObject.CreatePrimitive(PrimitiveType.Cube);
        box.name = name;
        box.transform.SetParent(transform);
        box.transform.position = MirrorPosition(position);
        box.transform.localScale = scale;
        if (material != null)
        {
            box.GetComponent<MeshRenderer>().material = material;
        }
    }

    private void AddDecorBox(string name, Vector3 position, Vector3 scale, Material material)
    {
        GameObject box = GameObject.CreatePrimitive(PrimitiveType.Cube);
        box.name = name;
        box.transform.SetParent(transform);
        box.transform.position = MirrorPosition(position);
        box.transform.localScale = scale;
        var collider = box.GetComponent<Collider>();
        if (collider != null)
        {
            DestroyImmediate(collider);
        }
        if (material != null)
        {
            box.GetComponent<MeshRenderer>().material = material;
        }
    }

    private static Vector3 MirrorPosition(Vector3 position)
    {
        position.x = MirrorX(position.x);
        return position;
    }

    private static float MirrorX(float x)
    {
        return PlanCenterX * 2f - x;
    }

    private static Vector3 GetDebugSpawnPosition(Vector3 fallback)
    {
        if (!TryGetDebugFloat("testX", out float x) || !TryGetDebugFloat("testZ", out float z))
        {
            return fallback;
        }

        return new Vector3(x, GetDebugFloat("testY", fallback.y), z);
    }

    private static float GetDebugFloat(string name, float fallback)
    {
        return TryGetDebugFloat(name, out float value) ? value : fallback;
    }

    private static bool TryGetDebugFloat(string name, out float value)
    {
        value = 0f;
        string url = Application.absoluteURL;
        if (string.IsNullOrEmpty(url))
        {
            return false;
        }

        int queryStart = url.IndexOf('?');
        if (queryStart < 0)
        {
            return false;
        }

        int hashStart = url.IndexOf('#', queryStart);
        string query = hashStart >= 0
            ? url.Substring(queryStart + 1, hashStart - queryStart - 1)
            : url.Substring(queryStart + 1);

        foreach (string part in query.Split('&'))
        {
            string[] pair = part.Split('=');
            if (pair.Length != 2 || pair[0] != name)
            {
                continue;
            }

            return float.TryParse(pair[1], NumberStyles.Float, CultureInfo.InvariantCulture, out value);
        }

        return false;
    }
}
