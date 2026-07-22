using System.Runtime.InteropServices;
using UnityEngine;

public class InteriorWebBridge : MonoBehaviour
{
    private const float PlanCenterX = -3.2f;

#if UNITY_WEBGL && !UNITY_EDITOR
    [DllImport("__Internal")]
    private static extern void NotifyUnityInteriorReady();

    [DllImport("__Internal")]
    private static extern void NotifyUnityInteriorExit();
#endif

    private void Start()
    {
        EnsureGeneratedSecondFloor();
        EnsureLighting();
        EnsurePlainInteriorMaterials();
        EnsureEntryDoor();
#if UNITY_WEBGL && !UNITY_EDITOR
        NotifyUnityInteriorReady();
#endif
    }

    private static void EnsureGeneratedSecondFloor()
    {
        var bootstrap = GameObject.Find("Interior Bootstrap");
        if (bootstrap == null)
        {
            return;
        }

        var builder = bootstrap.GetComponent<InteriorSceneBuilder>();
        if (builder == null)
        {
            return;
        }

        builder.EnsureSecondFloor();
    }

    public void EnterInterior(string json)
    {
        Debug.Log($"EnterInterior {json}");
    }

    public static void ExitInterior()
    {
#if UNITY_WEBGL && !UNITY_EDITOR
        NotifyUnityInteriorExit();
#else
        Debug.Log("ExitInterior requested.");
#endif
    }

    private static void EnsureEntryDoor()
    {
        if (GameObject.Find("Runtime visible entry door") != null)
        {
            return;
        }

        var doorMaterial = CreateMaterial("Runtime Entry Door Material", new Color(0.23f, 0.09f, 0.035f));
        var trimMaterial = CreateMaterial("Runtime Entry Door Trim Material", new Color(0.09f, 0.055f, 0.035f));
        var brassMaterial = CreateMaterial("Runtime Entry Door Brass Material", new Color(1.0f, 0.68f, 0.16f));
        brassMaterial.SetFloat("_Metallic", 0.45f);
        brassMaterial.SetFloat("_Glossiness", 0.55f);

        var root = new GameObject("Runtime visible entry door");
        const float x = -4.72f;
        const float z = -4.02f;

        var slab = AddDecorBox(root.transform, "Runtime entry door slab", new Vector3(x, 1.05f, z), new Vector3(1.14f, 2.12f, 0.055f), doorMaterial, true);
        slab.tag = "Finish";
        AddDecorBox(root.transform, "Runtime entry door header", new Vector3(x, 2.17f, z + 0.045f), new Vector3(1.34f, 0.13f, 0.08f), trimMaterial);
        AddDecorBox(root.transform, "Runtime entry door left jamb", new Vector3(x - 0.64f, 1.08f, z + 0.045f), new Vector3(0.1f, 2.22f, 0.08f), trimMaterial);
        AddDecorBox(root.transform, "Runtime entry door right jamb", new Vector3(x + 0.64f, 1.08f, z + 0.045f), new Vector3(0.1f, 2.22f, 0.08f), trimMaterial);
        AddDecorBox(root.transform, "Runtime entry door upper inset", new Vector3(x, 1.5f, z + 0.08f), new Vector3(0.68f, 0.58f, 0.035f), trimMaterial);
        AddDecorBox(root.transform, "Runtime entry door lower inset", new Vector3(x, 0.64f, z + 0.08f), new Vector3(0.68f, 0.64f, 0.035f), trimMaterial);
        AddDecorBox(root.transform, "Runtime entry door threshold", new Vector3(x, 0.04f, z + 0.12f), new Vector3(1.36f, 0.08f, 0.2f), trimMaterial);

        var handle = GameObject.CreatePrimitive(PrimitiveType.Sphere);
        handle.name = "Runtime entry door handle";
        handle.transform.SetParent(root.transform);
        handle.transform.position = new Vector3(MirrorX(x + 0.42f), 1.02f, z + 0.13f);
        handle.transform.localScale = new Vector3(0.12f, 0.12f, 0.055f);
        var handleCollider = handle.GetComponent<Collider>();
        if (handleCollider != null)
        {
            Destroy(handleCollider);
        }
        handle.GetComponent<MeshRenderer>().material = brassMaterial;
    }

    private static Material CreateMaterial(string name, Color color)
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
        material.SetFloat("_Glossiness", 0.16f);
        return material;
    }

    private static void EnsureLighting()
    {
        RenderSettings.ambientMode = UnityEngine.Rendering.AmbientMode.Flat;
        RenderSettings.ambientLight = new Color(0.42f, 0.40f, 0.34f);
        RenderSettings.fog = true;
        RenderSettings.fogColor = new Color(0.74f, 0.72f, 0.64f);
        RenderSettings.fogMode = FogMode.Linear;
        RenderSettings.fogStartDistance = 8f;
        RenderSettings.fogEndDistance = 30f;

        EnsurePointLight("Runtime hall warm light", new Vector3(-4.2f, 2.55f, 2.15f), 1.35f, 5.4f);
        EnsurePointLight("Runtime front room soft light", new Vector3(-2.0f, 2.55f, -1.6f), 1.05f, 6.2f);
        EnsurePointLight("Runtime kitchen soft light", new Vector3(-1.6f, 2.55f, 2.85f), 0.8f, 4.8f);
    }

    private static void EnsurePointLight(string name, Vector3 position, float intensity, float range)
    {
        if (GameObject.Find(name) != null)
        {
            return;
        }

        var lightObject = new GameObject(name);
        lightObject.transform.position = MirrorPosition(position);
        var light = lightObject.AddComponent<Light>();
        light.type = LightType.Point;
        light.color = new Color(1.0f, 0.86f, 0.62f);
        light.intensity = intensity;
        light.range = range;
        light.shadows = LightShadows.Soft;
    }

    private static void EnsurePlainInteriorMaterials()
    {
        var floorMaterial = CreateTexturedMaterial("Runtime Wood Floor Material", CreateWoodFloorTexture());
        var wallMaterial = CreateTexturedMaterial("Runtime Plaster Wall Material", CreatePlasterTexture());

        foreach (var renderer in FindObjectsByType<MeshRenderer>(FindObjectsSortMode.None))
        {
            if (renderer.name.Contains("Floor"))
            {
                renderer.material = floorMaterial;
            }
            else if (renderer.name.Contains("wall") || renderer.name.Contains("Wall") || renderer.name.Contains("solid") || renderer.name.Contains("Ceiling"))
            {
                renderer.material = wallMaterial;
            }
        }

        RemoveRuntimeSkirting();
    }

    private static Material CreateTexturedMaterial(string name, Texture2D texture)
    {
        var material = CreateMaterial(name, Color.white);
        material.mainTexture = texture;
        return material;
    }

    private static Texture2D CreateWoodFloorTexture()
    {
        const int size = 256;
        var texture = new Texture2D(size, size, TextureFormat.RGBA32, false);
        texture.wrapMode = TextureWrapMode.Repeat;
        texture.filterMode = FilterMode.Point;

        for (int y = 0; y < size; y++)
        {
            for (int x = 0; x < size; x++)
            {
                int board = y / 32;
                int seam = y % 32;
                float grain = Mathf.PerlinNoise(x * 0.08f, board * 0.37f) * 0.16f;
                float longGrain = Mathf.PerlinNoise(x * 0.025f, y * 0.018f) * 0.12f;
                float shade = 0.78f + grain + longGrain + (board % 2 == 0 ? 0.04f : -0.03f);

                if (seam <= 1 || seam >= 30)
                {
                    texture.SetPixel(x, y, new Color(0.32f, 0.20f, 0.12f, 1f));
                    continue;
                }

                texture.SetPixel(x, y, new Color(0.58f * shade, 0.39f * shade, 0.21f * shade, 1f));
            }
        }

        texture.Apply(false, true);
        return texture;
    }

    private static Texture2D CreatePlasterTexture()
    {
        const int size = 128;
        var texture = new Texture2D(size, size, TextureFormat.RGBA32, false);
        texture.wrapMode = TextureWrapMode.Repeat;
        texture.filterMode = FilterMode.Bilinear;

        for (int y = 0; y < size; y++)
        {
            for (int x = 0; x < size; x++)
            {
                float noise = Mathf.PerlinNoise(x * 0.12f, y * 0.12f) * 0.055f;
                float fine = Mathf.PerlinNoise(x * 0.42f + 17f, y * 0.42f + 11f) * 0.025f;
                float shade = 0.93f + noise + fine;
                texture.SetPixel(x, y, new Color(0.82f * shade, 0.80f * shade, 0.72f * shade, 1f));
            }
        }

        texture.Apply(false, true);
        return texture;
    }

    private static void RemoveRuntimeSkirting()
    {
        var existing = GameObject.Find("Runtime skirting");
        if (existing != null)
        {
            Destroy(existing);
        }
    }

    private static GameObject AddDecorBox(Transform parent, string name, Vector3 position, Vector3 scale, Material material, bool keepCollider = false)
    {
        var box = GameObject.CreatePrimitive(PrimitiveType.Cube);
        box.name = name;
        box.transform.SetParent(parent);
        box.transform.position = MirrorPosition(position);
        box.transform.localScale = scale;
        var collider = box.GetComponent<Collider>();
        if (collider != null && !keepCollider)
        {
            Destroy(collider);
        }
        else if (collider != null)
        {
            collider.isTrigger = true;
        }
        box.GetComponent<MeshRenderer>().material = material;
        return box;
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
}
