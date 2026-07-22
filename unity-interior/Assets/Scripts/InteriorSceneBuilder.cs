using System.Globalization;
using UnityEngine;

public class InteriorSceneBuilder : MonoBehaviour
{
    private const float WallHeight = 3.0f;
    private const float WallCenterY = WallHeight * 0.5f;
    private const float CeilingY = WallHeight + 0.05f;
    private const float CeilingThickness = 0.12f;
    private const float UpperFloorY = CeilingY + CeilingThickness * 0.5f;
    private const float UpperWallHeight = 2.45f;
    private const float UpperWallCenterY = UpperFloorY + UpperWallHeight * 0.5f;
    private const float UpperCeilingY = UpperFloorY + UpperWallHeight + 0.08f;
    private const float UpperPlanScale = 1.3f;
    private const float UpperPlanAnchorX = 5.55f;
    private const float UpperPlanAnchorZ = 1.427f;
    private const float UpperWorldAnchorX = -0.54f;
    private const float UpperWorldAnchorZ = 1.175f;
    private const float UpperBaseUnitX = 6.4f / 6f;
    private const float UpperBaseUnitZ = 8.2f / 4f;
    private const string StairOpeningMarkerName = "Upper floor stair opening marker v48 stairwell edge nudged right";
    private const float EntryDoorX = -4.72f;
    private const float EntryDoorZ = -4.02f;
    private const float PlanCenterX = -3.2f;

    [SerializeField] private Material wallMaterial;
    [SerializeField] private Material floorMaterial;
    [SerializeField] private Material doorMaterial;
    [SerializeField] private Material trimMaterial;
    [SerializeField] private Material metalMaterial;
    [SerializeField] private Material windowMaterial;
    [SerializeField] private Material darkWindowMaterial;
    [SerializeField] private Material frostedGlassMaterial;

    private void Start()
    {
        if (transform.childCount == 0 && GameObject.Find("Interior Player") == null)
        {
            BuildPrototype();
            return;
        }

        EnsureSecondFloor();
    }

    public void EnsureSecondFloor()
    {
        EnsureMaterials();
        RemoveBadGroundFloorStrays();

        if (GameObject.Find(StairOpeningMarkerName) == null)
        {
            RemoveLegacyGroundCeiling();
            RemoveGroundCeilingFinish();
            AddGroundCeiling();
            RemoveGeneratedSecondFloor();
            BuildSecondFloor();
        }
    }

    public void BuildPrototype()
    {
        EnsureMaterials();
        BuildGroundFloor();
        BuildSecondFloor();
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

        if (windowMaterial == null)
        {
            windowMaterial = CreateSolidMaterial("Interior Window Glass Material", new Color(0.55f, 0.72f, 0.74f));
        }

        if (darkWindowMaterial == null)
        {
            darkWindowMaterial = CreateSolidMaterial("Interior Dark Window Recess Material", new Color(0.07f, 0.08f, 0.08f));
        }

        if (frostedGlassMaterial == null)
        {
            frostedGlassMaterial = CreateTransparentMaterial("Interior Frosted Glass Material", new Color(0.64f, 0.78f, 0.76f, 0.62f));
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

    private static Material CreateTransparentMaterial(string name, Color color)
    {
        Material material = CreateSolidMaterial(name, color);
        material.SetFloat("_Mode", 3f);
        material.SetInt("_SrcBlend", (int)UnityEngine.Rendering.BlendMode.SrcAlpha);
        material.SetInt("_DstBlend", (int)UnityEngine.Rendering.BlendMode.OneMinusSrcAlpha);
        material.SetInt("_ZWrite", 0);
        material.DisableKeyword("_ALPHATEST_ON");
        material.EnableKeyword("_ALPHABLEND_ON");
        material.DisableKeyword("_ALPHAPREMULTIPLY_ON");
        material.renderQueue = 3000;
        return material;
    }

    private void BuildGroundFloor()
    {
        AddBox("Floor", new Vector3(-3.2f, -0.05f, 0f), new Vector3(6.4f, 0.1f, 8.2f), floorMaterial);
        AddGroundCeiling();

        AddWall("Left exterior wall", -6.4f, 0f, 0.12f, 8.2f);
        AddWall("Party wall", 0f, 0f, 0.12f, 8.2f);
        AddBox("Front wall left", new Vector3(-5.86f, WallCenterY, -4.1f), new Vector3(1.08f, WallHeight, 0.12f), wallMaterial);
        AddBox("Front wall right", new Vector3(-2.1f, WallCenterY, -4.1f), new Vector3(4.2f, WallHeight, 0.12f), wallMaterial);
        AddBox("Front door over-wall", new Vector3(EntryDoorX, 2.61f, -4.1f), new Vector3(1.72f, 0.78f, 0.12f), wallMaterial);
        AddBox("Back wall", new Vector3(-3.2f, WallCenterY, 4.1f), new Vector3(6.4f, WallHeight, 0.12f), wallMaterial);

        AddWall("Central front wall", -3.9f, -3.48f, 0.12f, 0.94f);
        AddWall("Central back wall", -3.9f, -0.315f, 0.12f, 3.87f);
        AddBox("Cross wall middle", new Vector3(-3.22f, WallCenterY, 1.5f), new Vector3(1.18f, WallHeight, 0.12f), wallMaterial);
        AddBox("Cross wall right", new Vector3(-0.77f, WallCenterY, 1.5f), new Vector3(1.54f, WallHeight, 0.12f), wallMaterial);
        AddBox("Stair top cross wall", new Vector3(-5.45f, WallCenterY, 1.5f), new Vector3(1.60f, WallHeight, 0.12f), wallMaterial);
        AddBox("Front room central junction seal", new Vector3(-3.77f, WallCenterY + 0.04f, 1.47f), new Vector3(0.28f, WallHeight + 0.08f, 0.26f), wallMaterial);

        AddWall("Stair corridor wall", -5.36f, -0.39f, 0.15f, 4.18f);

        AddExteriorWindows();
        AddGroundFloorLights();
        AddStairRun();
        AddEntryDoor();
    }

    private void AddExteriorWindows()
    {
        AddWallWindow("Front room front window", -2.15f, -4.01f, 1.36f, 0.92f);
        AddWallWindow("Rear left room back window", -4.75f, 4.01f, 1.36f, 0.92f);
        AddWallWindow("Kitchen back window", -2.15f, 4.01f, 1.36f, 0.92f);
    }

    private void BuildSecondFloor()
    {
        AddUpperFloor();
        AddUpperCeiling("Upper ceiling", 3f, 2f, 6f, 4f);

        AddUpperWallX("Upper left exterior wall", 0f, 2f, 0.12f, 4f);
        AddUpperWallX("Upper right exterior wall", 6f, 2f, 0.12f, 4f);
        AddUpperWallZ("Upper front exterior wall", 3f, 0f, 6f, 0.12f);
        AddUpperWallZ("Upper back exterior wall", 3f, 4f, 6f, 0.12f);

        AddUpperWallZ("Upper bedroom divider", 1.425f, 2f, 2.85f, 0.12f);
        AddUpperWallX("Upper bedroom corridor wall", 4f, 2.475f, 0.12f, 3.05f);
        AddUpperWallZ("Upper bathroom separator wall left return", 4.2f, 2.82f, 0.4f, 0.12f);
        AddUpperWallZ("Upper bathroom separator wall right return", 5.45f, 2.82f, 1.1f, 0.12f);
        AddUpperBathroomDoor();
        AddUpperWallWindow("Bedroom 1 upper window", 1.475f, 0f, 1.12f, 1.04f);
        AddUpperWallWindow("Corridor upper window", 4.975f, 0f, 0.94f, 0.96f);
        AddUpperWallWindow("Bedroom 2 upper window", 1.675f, 4f, 1.12f, 1.04f);
        AddUpperWallWindow("Bathroom upper window", 5.125f, 4f, 0.94f, 0.96f);
        AddUpperFloorLights();
        AddUpperStairOpeningGuardrails();

        GameObject marker = new GameObject(StairOpeningMarkerName);
        marker.transform.SetParent(transform);
        marker.transform.position = new Vector3(-3.2f, UpperFloorY, 0f);
    }

    private void AddWallWindow(string name, float x, float z, float width, float height)
    {
        const float centerY = 1.62f;
        const float trimDepth = 0.06f;
        const float trimWidth = 0.07f;
        const float glassDepth = 0.018f;
        const float glassZOffset = 0.018f;
        const float trimZOffset = 0.07f;
        float faceDirection = z < 0f ? 1f : -1f;
        float glassZ = z + glassZOffset * faceDirection;
        float trimZ = z + trimZOffset * faceDirection;

        AddDecorBox($"{name} glass", new Vector3(x, centerY, glassZ), new Vector3(width - 0.14f, height - 0.14f, glassDepth), windowMaterial);
        AddDecorBox($"{name} top trim", new Vector3(x, centerY + height * 0.5f, trimZ), new Vector3(width, trimWidth, trimDepth), trimMaterial);
        AddDecorBox($"{name} bottom trim", new Vector3(x, centerY - height * 0.5f, trimZ), new Vector3(width, trimWidth, trimDepth), trimMaterial);
        AddDecorBox($"{name} left trim", new Vector3(x - width * 0.5f, centerY, trimZ), new Vector3(trimWidth, height, trimDepth), trimMaterial);
        AddDecorBox($"{name} right trim", new Vector3(x + width * 0.5f, centerY, trimZ), new Vector3(trimWidth, height, trimDepth), trimMaterial);
        AddDecorBox($"{name} vertical muntin", new Vector3(x, centerY, trimZ), new Vector3(trimWidth * 0.72f, height - 0.1f, trimDepth), trimMaterial);
        AddDecorBox($"{name} meeting rail", new Vector3(x, centerY, trimZ), new Vector3(width - 0.1f, trimWidth * 0.72f, trimDepth), trimMaterial);
    }

    private void AddUpperWallWindow(string name, float planX, float planZ, float width, float height)
    {
        const float trimDepth = 0.06f;
        const float trimWidth = 0.07f;
        const float glassDepth = 0.026f;
        const float glassZOffset = 0.135f;
        const float trimZOffset = 0.165f;
        float x = UpperPlanX(planX);
        float z = UpperPlanZ(planZ);
        float windowWidth = UpperPlanUnscaledWidth(width);
        float centerY = UpperFloorY + 1.42f;
        float faceDirection = planZ <= 0f ? -1f : 1f;
        float recessZ = z + 0.105f * faceDirection;
        float glassZ = z + glassZOffset * faceDirection;
        float visibleGlassZ = z + (trimZOffset + 0.018f) * faceDirection;
        float trimZ = z + trimZOffset * faceDirection;

        AddDecorBoxDirect($"{name} dark recess", new Vector3(x, centerY, recessZ), new Vector3(windowWidth - 0.04f, height - 0.04f, 0.024f), darkWindowMaterial);
        AddDecorBoxDirect($"{name} glass", new Vector3(x, centerY, glassZ), new Vector3(windowWidth - 0.22f, height - 0.22f, glassDepth), windowMaterial);
        AddDecorBoxDirect($"{name} top trim", new Vector3(x, centerY + height * 0.5f, trimZ), new Vector3(windowWidth, trimWidth, trimDepth), trimMaterial);
        AddDecorBoxDirect($"{name} bottom trim", new Vector3(x, centerY - height * 0.5f, trimZ), new Vector3(windowWidth, trimWidth, trimDepth), trimMaterial);
        AddDecorBoxDirect($"{name} left trim", new Vector3(x - windowWidth * 0.5f, centerY, trimZ), new Vector3(trimWidth, height, trimDepth), trimMaterial);
        AddDecorBoxDirect($"{name} right trim", new Vector3(x + windowWidth * 0.5f, centerY, trimZ), new Vector3(trimWidth, height, trimDepth), trimMaterial);
        AddDecorBoxDirect($"{name} vertical muntin", new Vector3(x, centerY, trimZ), new Vector3(trimWidth * 0.72f, height - 0.1f, trimDepth), trimMaterial);
        AddDecorBoxDirect($"{name} meeting rail", new Vector3(x, centerY, trimZ), new Vector3(windowWidth - 0.1f, trimWidth * 0.72f, trimDepth), trimMaterial);
        AddUpperVisibleWindowPanes(name, x, centerY, visibleGlassZ, windowWidth, height);
    }

    private void AddUpperBathroomDoor()
    {
        const float planX = 4.65f;
        const float planZ = 2.82f;
        const float planWidth = 0.48f;
        const float doorHeight = 1.98f;
        const float doorThickness = 0.035f;
        const float frameThickness = 0.055f;
        const float frameDepth = 0.08f;
        float x = UpperPlanX(planX);
        float z = UpperPlanZ(planZ);
        float width = UpperPlanWidth(planWidth);
        float centerY = UpperFloorY + doorHeight * 0.5f;
        float trimY = UpperFloorY + doorHeight + frameThickness * 0.5f;
        float handleY = UpperFloorY + 0.95f;
        float frontZ = z - 0.04f;

        AddDecorBoxDirect("Upper bathroom frosted glass door pane", new Vector3(x, centerY, z), new Vector3(width, doorHeight, doorThickness), frostedGlassMaterial);
        AddDecorBoxDirect("Upper bathroom door top trim", new Vector3(x, trimY, frontZ), new Vector3(width + frameThickness * 2f, frameThickness, frameDepth), trimMaterial);
        AddDecorBoxDirect("Upper bathroom door left trim", new Vector3(x - width * 0.5f - frameThickness * 0.5f, centerY, frontZ), new Vector3(frameThickness, doorHeight + frameThickness, frameDepth), trimMaterial);
        AddDecorBoxDirect("Upper bathroom door right trim", new Vector3(x + width * 0.5f + frameThickness * 0.5f, centerY, frontZ), new Vector3(frameThickness, doorHeight + frameThickness, frameDepth), trimMaterial);
        AddDecorBoxDirect("Upper bathroom door bottom rail", new Vector3(x, UpperFloorY + 0.11f, frontZ), new Vector3(width, 0.10f, frameDepth), trimMaterial);
        AddDecorBoxDirect("Upper bathroom door handle", new Vector3(x + width * 0.32f, handleY, frontZ - 0.035f), new Vector3(0.07f, 0.15f, 0.04f), metalMaterial);

        float wallTopY = UpperFloorY + UpperWallHeight;
        float headerBottomY = UpperFloorY + doorHeight + frameThickness;
        float headerHeight = wallTopY - headerBottomY;
        if (headerHeight > 0f)
        {
            AddBoxDirect(
                "Upper bathroom door over-wall slab",
                new Vector3(x, headerBottomY + headerHeight * 0.5f, z),
                new Vector3(width + frameThickness * 2f, headerHeight, UpperPlanDepth(0.12f)),
                wallMaterial);
        }
    }

    private void AddUpperVisibleWindowPanes(string name, float x, float centerY, float z, float width, float height)
    {
        const float paneDepth = 0.018f;
        const float centerGap = 0.075f;
        const float railGap = 0.075f;
        float paneWidth = (width - 0.16f - centerGap) * 0.5f;
        float paneHeight = (height - 0.16f - railGap) * 0.5f;
        float paneOffsetX = paneWidth * 0.5f + centerGap * 0.5f;
        float paneOffsetY = paneHeight * 0.5f + railGap * 0.5f;

        AddDecorBoxDirect($"{name} upper left glass pane", new Vector3(x - paneOffsetX, centerY + paneOffsetY, z), new Vector3(paneWidth, paneHeight, paneDepth), windowMaterial);
        AddDecorBoxDirect($"{name} upper right glass pane", new Vector3(x + paneOffsetX, centerY + paneOffsetY, z), new Vector3(paneWidth, paneHeight, paneDepth), windowMaterial);
        AddDecorBoxDirect($"{name} lower left glass pane", new Vector3(x - paneOffsetX, centerY - paneOffsetY, z), new Vector3(paneWidth, paneHeight, paneDepth), windowMaterial);
        AddDecorBoxDirect($"{name} lower right glass pane", new Vector3(x + paneOffsetX, centerY - paneOffsetY, z), new Vector3(paneWidth, paneHeight, paneDepth), windowMaterial);
    }

    private void AddGroundFloorLights()
    {
        AddRoomLight("Lobby ceiling light", MirrorX(-4.72f), 2.72f, -3.32f, 3.0f, 1.8f);
        AddRoomLight("Front room ceiling light", MirrorX(-1.95f), 2.72f, -1.2f, 4.2f, 2.2f);
        AddRoomLight("Kitchen ceiling light", MirrorX(-1.95f), 2.72f, 2.85f, 3.8f, 2.0f);
        AddRoomLight("Rear stair room ceiling light", MirrorX(-4.95f), 2.72f, 2.85f, 3.2f, 1.7f);
        AddRoomLight("Stairwell ceiling light", MirrorX(-5.86f), 2.65f, -0.85f, 2.8f, 1.55f);
    }

    private void AddUpperFloorLights()
    {
        AddRoomLight("Bedroom 1 ceiling light", UpperPlanX(1.9f), UpperCeilingY - 0.24f, UpperPlanZ(1.05f), 3.4f, 1.85f);
        AddRoomLight("Bedroom 2 ceiling light", UpperPlanX(1.9f), UpperCeilingY - 0.24f, UpperPlanZ(3.05f), 3.4f, 1.85f);
        AddRoomLight("Upper corridor ceiling light", UpperPlanX(4.85f), UpperCeilingY - 0.24f, UpperPlanZ(0.72f), 2.6f, 1.45f);
        AddRoomLight("Bathroom ceiling light", UpperPlanX(5.05f), UpperCeilingY - 0.24f, UpperPlanZ(3.0f), 2.5f, 1.35f);
    }

    private void AddRoomLight(string name, float x, float y, float z, float range, float intensity)
    {
        GameObject lightObject = new GameObject(name);
        lightObject.transform.SetParent(transform);
        lightObject.transform.position = new Vector3(x, y, z);

        Light light = lightObject.AddComponent<Light>();
        light.type = LightType.Point;
        light.range = range;
        light.intensity = intensity;
        light.color = new Color(1.0f, 0.86f, 0.62f);
        light.shadows = LightShadows.None;

        AddDecorBoxDirect($"{name} fixture", new Vector3(x, y + 0.04f, z), new Vector3(0.32f, 0.035f, 0.32f), metalMaterial);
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

    private static void RemoveLegacyGroundCeiling()
    {
        GameObject legacyCeiling = GameObject.Find("Ceiling");
        if (legacyCeiling == null)
        {
            return;
        }

        if (Application.isPlaying)
        {
            Destroy(legacyCeiling);
        }
        else
        {
            DestroyImmediate(legacyCeiling);
        }
    }

    private static void RemoveGroundCeilingFinish()
    {
        string[] names =
        {
            "Ground floor ceiling finish",
            "Ground floor ceiling finish left of stair opening",
            "Ground floor ceiling finish front of stair opening",
            "Ground floor ceiling finish back of stair opening"
        };

        foreach (string name in names)
        {
            DestroyIfFound(name);
        }
    }

    private static void RemoveGeneratedSecondFloor()
    {
        string[] exactNames =
        {
            "Upper floor slab",
            "Upper floor stair opening marker",
            "Upper floor stair opening marker v2",
            "Upper floor stair opening marker v3",
            "Upper floor stair opening marker v4",
            "Upper floor stair opening marker v5 no stairwell opening",
            "Upper floor stair opening marker v6 raised ceiling",
            "Upper floor stair opening marker v7 stair ceiling cut",
            "Upper floor stair opening marker v8 longer stair ceiling cut",
            "Upper floor stair opening marker v9 extended stair ceiling cut",
            "Upper floor stair opening marker v10 no exposed stair floor finish",
            "Upper floor stair opening marker v11 no visible room markers",
            "Upper floor stair opening marker v12 restored stair landing floor",
            "Upper floor stair opening marker v13 thin stair landing platform",
            "Upper floor stair opening marker v14 raised stair landing handoff",
            "Upper floor stair opening marker v15 restored kitchen ceiling",
            "Upper floor stair opening marker v16 aligned upper floor height",
            "Upper floor stair opening marker v17 clear landing collider overlap",
            "Upper floor stair opening marker v18 shallow stair landing run",
            "Upper floor stair opening marker v19 cut visual stair ceiling",
            "Upper floor stair opening marker v20 final tread reaches upper floor",
            "Upper floor stair opening marker v21 clear cross wall from stair run",
            "Upper floor stair opening marker v22 lined stairwell opening",
            "Upper floor stair opening marker v23 top-only stairwell edge caps",
            "Upper floor stair opening marker v24 no stairwell trim",
            "Upper floor stair opening marker v25 remove kitchen pillar",
            "Upper floor stair opening marker v26 stairs contained before kitchen",
            "Upper floor stair opening marker v27 shorter top tread",
            "Upper floor stair opening marker v28 restored kitchen stair partition",
            "Upper floor stair opening marker v29 remove misplaced kitchen partition",
            "Upper floor stair opening marker v30 restored stair top wall",
            "Upper floor stair opening marker v31 second floor from drawing",
            "Upper floor stair opening marker v32 expanded upstairs footprint",
            "Upper floor stair opening marker v33 upstairs right wall aligned to stairs",
            "Upper floor stair opening marker v34 upstairs wood floor finish",
            "Upper floor stair opening marker v35 normal upstairs windows",
            "Upper floor stair opening marker v36 recessed upstairs windows",
            "Upper floor stair opening marker v37 visible upstairs glass panes",
            "Upper floor stair opening marker v38 larger upstairs glass panes",
            "Upper floor stair opening marker v39 room ceiling lights",
            "Upper floor stair opening marker v40 bathroom separator doorway",
            "Upper floor stair opening marker v41 clear stair approach",
            "Upper floor stair opening marker v42 bathroom wall beyond stair void",
            "Upper floor stair opening marker v43 stair opening guardrails",
            StairOpeningMarkerName,
            "Upper stairwell left side liner",
            "Upper stairwell right side liner",
            "Upper stairwell front end liner",
            "Upper stairwell back end liner",
            "Upper stairwell left edge cap",
            "Upper stairwell right edge cap",
            "Upper stairwell front edge cap",
            "Upper stairwell back edge cap",
            "Upper stair landing platform",
            "Upper floor slab front",
            "Upper floor slab back",
            "Upper floor slab left",
            "Upper floor slab right",
            "Upper bathroom separator wall left of doorway",
            "Upper bathroom separator wall right of doorway",
            "Upper bathroom separator wall safe stub",
            "Upper bathroom separator wall left return",
            "Upper bathroom separator wall right return",
            "Upper stair opening left guardrail",
            "Upper stair opening right guardrail",
            "Upper stair opening front guardrail",
            "Upper stair opening left balustrade safety panel",
            "Upper stair opening right balustrade safety panel",
            "Upper stair opening front balustrade safety panel",
            "Upper stair opening left balustrade handrail",
            "Upper stair opening right balustrade handrail",
            "Upper stair opening front balustrade handrail",
            "Upper stair opening left balustrade lower rail",
            "Upper stair opening right balustrade lower rail",
            "Upper stair opening front balustrade lower rail",
            "Upper stair opening left balustrade post 1",
            "Upper stair opening left balustrade post 2",
            "Upper stair opening left balustrade post 3",
            "Upper stair opening left balustrade post 4",
            "Upper stair opening left balustrade post 5",
            "Upper stair opening right balustrade post 1",
            "Upper stair opening right balustrade post 2",
            "Upper stair opening right balustrade post 3",
            "Upper stair opening right balustrade post 4",
            "Upper stair opening right balustrade post 5",
            "Upper stair opening front balustrade post 1",
            "Upper stair opening front balustrade post 2",
            "Upper stair opening front balustrade post 3",
            "Upper bedroom 1 floor",
            "Upper bedroom 2 floor",
            "Upper corridor floor",
            "Upper bathroom floor",
            "Upper stairs landing floor",
            "Upper ceiling",
            "Bedroom 1 marker",
            "Bedroom 2 marker",
            "Corridor marker",
            "Bathroom marker",
            "Stairs landing marker",
            "Lobby ceiling light",
            "Front room ceiling light",
            "Kitchen ceiling light",
            "Rear stair room ceiling light",
            "Stairwell ceiling light",
            "Bedroom 1 ceiling light",
            "Bedroom 2 ceiling light",
            "Upper corridor ceiling light",
            "Bathroom ceiling light",
            "Lobby ceiling light fixture",
            "Front room ceiling light fixture",
            "Kitchen ceiling light fixture",
            "Rear stair room ceiling light fixture",
            "Stairwell ceiling light fixture",
            "Bedroom 1 ceiling light fixture",
            "Bedroom 2 ceiling light fixture",
            "Upper corridor ceiling light fixture",
            "Bathroom ceiling light fixture"
        };

        foreach (string exactName in exactNames)
        {
            DestroyIfFound(exactName);
        }

        foreach (GameObject obj in FindObjectsByType<GameObject>(FindObjectsSortMode.None))
        {
            if (
                obj.name.StartsWith("Upper ", System.StringComparison.Ordinal) ||
                obj.name.StartsWith("Bedroom 1 upper window", System.StringComparison.Ordinal) ||
                obj.name.StartsWith("Bedroom 2 upper window", System.StringComparison.Ordinal) ||
                obj.name.StartsWith("Corridor upper window", System.StringComparison.Ordinal) ||
                obj.name.StartsWith("Bathroom upper window", System.StringComparison.Ordinal))
            {
                DestroyGeneratedObject(obj);
            }
        }
    }

    private static void RemoveBadGroundFloorStrays()
    {
        DestroyIfFound("Cross wall left stair-side return");
        DestroyIfFound("Kitchen stair partition wall");
    }

    private static void DestroyIfFound(string name)
    {
        GameObject obj = GameObject.Find(name);
        if (obj != null)
        {
            DestroyGeneratedObject(obj);
        }
    }

    private static void DestroyGeneratedObject(GameObject obj)
    {
        if (Application.isPlaying)
        {
            Destroy(obj);
        }
        else
        {
            DestroyImmediate(obj);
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
        controller.stepOffset = 0.36f;
        controller.slopeLimit = 50f;
        controller.skinWidth = 0.035f;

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

    private void AddGroundCeiling()
    {
        const float cutMinX = -1.08f;
        const float cutMaxX = 0.18f;
        const float cutMinZ = -2.35f;
        const float cutMaxZ = 1.36f;

        AddGroundCeilingSegment("Ground floor ceiling finish left of stair opening", -6.4f, cutMinX, -4.1f, 4.1f);
        AddGroundCeilingSegment("Ground floor ceiling finish front of stair opening", cutMinX, cutMaxX, -4.1f, cutMinZ);
        AddGroundCeilingSegment("Ground floor ceiling finish back of stair opening", cutMinX, cutMaxX, cutMaxZ, 4.1f);
    }

    private void AddGroundCeilingSegment(string name, float minX, float maxX, float minZ, float maxZ)
    {
        float width = maxX - minX;
        float depth = maxZ - minZ;
        if (width <= 0f || depth <= 0f)
        {
            return;
        }

        AddDecorBoxDirect(
            name,
            new Vector3((minX + maxX) * 0.5f, CeilingY, (minZ + maxZ) * 0.5f),
            new Vector3(width, CeilingThickness, depth),
            wallMaterial);
    }

    private void AddUpperFloor()
    {
        const float cutMinX = -1.08f;
        const float cutMaxX = 0.18f;
        const float cutMinZ = -2.20f;
        const float cutMaxZ = 1.36f;
        float minX = Mathf.Min(UpperPlanX(0f), UpperPlanX(6f));
        float maxX = Mathf.Max(UpperPlanX(0f), UpperPlanX(6f));
        float minZ = Mathf.Min(UpperPlanZ(0f), UpperPlanZ(4f));
        float maxZ = Mathf.Max(UpperPlanZ(0f), UpperPlanZ(4f));

        AddUpperFloorSegment("Upper floor slab left of stair ceiling cut", minX, cutMinX, minZ, maxZ);
        AddUpperFloorSegment("Upper floor slab front of stair ceiling cut", cutMinX, cutMaxX, minZ, cutMinZ);
        AddUpperFloorSegment("Upper floor slab back of stair ceiling cut", cutMinX, cutMaxX, cutMaxZ, maxZ);
        AddUpperFloorSegment("Upper floor slab right of stair ceiling cut", cutMaxX, maxX, minZ, maxZ);

        AddUpperFloorFinishSegment("Upper floor wood finish left of stair opening", minX, cutMinX, minZ, maxZ);
        AddUpperFloorFinishSegment("Upper floor wood finish front of stair opening", cutMinX, cutMaxX, minZ, cutMinZ);
        AddUpperFloorFinishSegment("Upper floor wood finish back of stair opening", cutMinX, cutMaxX, cutMaxZ, maxZ);
        AddUpperFloorFinishSegment("Upper floor wood finish right of stair opening", cutMaxX, maxX, minZ, maxZ);
    }

    private void AddUpperStairOpeningGuardrails()
    {
        const float cutMinX = -1.08f;
        const float cutMaxX = 0f;
        const float cutMinZ = -2.20f;
        const float cutMaxZ = 1.36f;
        const float panelThickness = 0.035f;
        const float panelHeight = 0.82f;
        const float handrailThickness = 0.09f;
        const float lowerRailThickness = 0.055f;
        const float postThickness = 0.085f;
        const float postHeight = 0.92f;
        float panelCenterY = UpperFloorY + panelHeight * 0.5f;
        float handrailY = UpperFloorY + 0.92f;
        float lowerRailY = UpperFloorY + 0.33f;
        float postCenterY = UpperFloorY + postHeight * 0.5f;
        float openingDepth = cutMaxZ - cutMinZ;
        float openingWidth = cutMaxX - cutMinX;

        AddBoxDirect(
            "Upper stair opening left balustrade safety panel",
            new Vector3(cutMinX - panelThickness * 0.5f, panelCenterY, (cutMinZ + cutMaxZ) * 0.5f),
            new Vector3(panelThickness, panelHeight, openingDepth),
            windowMaterial);
        AddBoxDirect(
            "Upper stair opening right balustrade safety panel",
            new Vector3(cutMaxX + panelThickness * 0.5f, panelCenterY, (cutMinZ + cutMaxZ) * 0.5f),
            new Vector3(panelThickness, panelHeight, openingDepth),
            windowMaterial);
        AddBoxDirect(
            "Upper stair opening front balustrade safety panel",
            new Vector3((cutMinX + cutMaxX) * 0.5f, panelCenterY, cutMinZ - panelThickness * 0.5f),
            new Vector3(openingWidth + postThickness * 2f, panelHeight, panelThickness),
            windowMaterial);

        AddBalustradeRunZ("Upper stair opening left balustrade", cutMinX - postThickness * 0.5f, cutMinZ, cutMaxZ, postCenterY, handrailY, lowerRailY, postHeight, postThickness, handrailThickness, lowerRailThickness);
        AddBalustradeRunZ("Upper stair opening right balustrade", cutMaxX + postThickness * 0.5f, cutMinZ, cutMaxZ, postCenterY, handrailY, lowerRailY, postHeight, postThickness, handrailThickness, lowerRailThickness);
        AddBalustradeRunX("Upper stair opening front balustrade", cutMinX, cutMaxX, cutMinZ - postThickness * 0.5f, postCenterY, handrailY, lowerRailY, postHeight, postThickness, handrailThickness, lowerRailThickness);
    }

    private void AddBalustradeRunZ(string name, float x, float minZ, float maxZ, float postCenterY, float handrailY, float lowerRailY, float postHeight, float postThickness, float handrailThickness, float lowerRailThickness)
    {
        float length = maxZ - minZ;
        AddBoxDirect($"{name} handrail", new Vector3(x, handrailY, (minZ + maxZ) * 0.5f), new Vector3(postThickness * 1.35f, handrailThickness, length + postThickness), trimMaterial);
        AddBoxDirect($"{name} lower rail", new Vector3(x, lowerRailY, (minZ + maxZ) * 0.5f), new Vector3(postThickness, lowerRailThickness, length), trimMaterial);

        for (int i = 0; i < 5; i++)
        {
            float t = i / 4f;
            float z = Mathf.Lerp(minZ, maxZ, t);
            AddBoxDirect($"{name} post {i + 1}", new Vector3(x, postCenterY, z), new Vector3(postThickness, postHeight, postThickness), trimMaterial);
        }
    }

    private void AddBalustradeRunX(string name, float minX, float maxX, float z, float postCenterY, float handrailY, float lowerRailY, float postHeight, float postThickness, float handrailThickness, float lowerRailThickness)
    {
        float length = maxX - minX;
        AddBoxDirect($"{name} handrail", new Vector3((minX + maxX) * 0.5f, handrailY, z), new Vector3(length + postThickness, handrailThickness, postThickness * 1.35f), trimMaterial);
        AddBoxDirect($"{name} lower rail", new Vector3((minX + maxX) * 0.5f, lowerRailY, z), new Vector3(length, lowerRailThickness, postThickness), trimMaterial);

        for (int i = 0; i < 3; i++)
        {
            float t = i / 2f;
            float x = Mathf.Lerp(minX, maxX, t);
            AddBoxDirect($"{name} post {i + 1}", new Vector3(x, postCenterY, z), new Vector3(postThickness, postHeight, postThickness), trimMaterial);
        }
    }

    private void AddUpperFloorSegment(string name, float minX, float maxX, float minZ, float maxZ)
    {
        float width = maxX - minX;
        float depth = maxZ - minZ;
        if (width <= 0f || depth <= 0f)
        {
            return;
        }

        var center = new Vector3((minX + maxX) * 0.5f, UpperFloorY - 0.05f, (minZ + maxZ) * 0.5f);
        var slabScale = new Vector3(width, 0.10f, depth);
        AddBoxDirect(name, center, slabScale, wallMaterial);
    }

    private void AddUpperFloorFinishSegment(string name, float minX, float maxX, float minZ, float maxZ)
    {
        float width = maxX - minX;
        float depth = maxZ - minZ;
        if (width <= 0f || depth <= 0f)
        {
            return;
        }

        var center = new Vector3((minX + maxX) * 0.5f, UpperFloorY + 0.012f, (minZ + maxZ) * 0.5f);
        var scale = new Vector3(width, 0.018f, depth);
        AddDecorBoxDirect(name, center, scale, floorMaterial);
    }

    private void AddUpperRoomFloor(string name, float planX, float planZ, float planWidth, float planDepth)
    {
        AddBoxDirect(
            name,
            new Vector3(UpperPlanX(planX), UpperFloorY - 0.05f, UpperPlanZ(planZ)),
            new Vector3(UpperPlanWidth(planWidth), 0.10f, UpperPlanDepth(planDepth)),
            floorMaterial);
    }

    private void AddUpperCeiling(string name, float planX, float planZ, float planWidth, float planDepth)
    {
        AddBoxDirect(
            name,
            new Vector3(UpperPlanX(planX), UpperCeilingY, UpperPlanZ(planZ)),
            new Vector3(UpperPlanWidth(planWidth), CeilingThickness, UpperPlanDepth(planDepth)),
            wallMaterial);
    }

    private void AddUpperWallX(string name, float planX, float planZ, float planWidth, float planDepth)
    {
        AddBoxDirect(
            name,
            new Vector3(UpperPlanX(planX), UpperWallCenterY, UpperPlanZ(planZ)),
            new Vector3(UpperPlanWidth(planWidth), UpperWallHeight, UpperPlanDepth(planDepth)),
            wallMaterial);
    }

    private void AddUpperWallZ(string name, float planX, float planZ, float planWidth, float planDepth)
    {
        AddBoxDirect(
            name,
            new Vector3(UpperPlanX(planX), UpperWallCenterY, UpperPlanZ(planZ)),
            new Vector3(UpperPlanWidth(planWidth), UpperWallHeight, UpperPlanDepth(planDepth)),
            wallMaterial);
    }

    private void AddUpperRoomMarker(string name, float planX, float planZ, Color color)
    {
        var markerMaterial = CreateSolidMaterial($"{name} material", color);
        AddDecorBoxDirect(
            name,
            new Vector3(UpperPlanX(planX), UpperFloorY + 0.012f, UpperPlanZ(planZ)),
            new Vector3(0.55f, 0.018f, 0.55f),
            markerMaterial);
    }

    private void AddStairRun()
    {
        const int stepCount = 16;
        const float startZ = -2.05f;
        const float stepDepth = 0.215f;
        const float treadThickness = 0.08f;
        const float startY = 0.12f;
        const float landingTopY = UpperFloorY + 0.04f;
        const float finalTreadDepth = 0.40f;
        float stepRise = (landingTopY - treadThickness * 0.5f - startY) / (stepCount - 1);

        for (int i = 0; i < stepCount; i++)
        {
            float z = startZ + i * stepDepth;
            float y = startY + i * stepRise;
            float depth = i == stepCount - 1 ? finalTreadDepth : 0.36f;
            AddBox($"Stair tread {i + 1}", new Vector3(-5.86f, y, z), new Vector3(0.82f, treadThickness, depth), floorMaterial);
            AddBox($"Stair riser {i + 1}", new Vector3(-5.86f, y - 0.08f, z - stepDepth * 0.5f), new Vector3(0.82f, 0.16f, 0.05f), trimMaterial);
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

    private void AddBoxDirect(string name, Vector3 position, Vector3 scale, Material material)
    {
        GameObject box = GameObject.CreatePrimitive(PrimitiveType.Cube);
        box.name = name;
        box.transform.SetParent(transform);
        box.transform.position = position;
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

    private void AddDecorBoxDirect(string name, Vector3 position, Vector3 scale, Material material)
    {
        GameObject box = GameObject.CreatePrimitive(PrimitiveType.Cube);
        box.name = name;
        box.transform.SetParent(transform);
        box.transform.position = position;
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

    private static float UpperPlanX(float x)
    {
        return UpperWorldAnchorX + (x - UpperPlanAnchorX) * UpperBaseUnitX * UpperPlanScale;
    }

    private static float UpperPlanZ(float z)
    {
        return UpperWorldAnchorZ - (z - UpperPlanAnchorZ) * UpperBaseUnitZ * UpperPlanScale;
    }

    private static float UpperPlanWidth(float width)
    {
        return width * UpperBaseUnitX * UpperPlanScale;
    }

    private static float UpperPlanUnscaledWidth(float width)
    {
        return width * UpperBaseUnitX;
    }

    private static float UpperPlanDepth(float depth)
    {
        return depth * UpperBaseUnitZ * UpperPlanScale;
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
