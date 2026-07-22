using System.IO;
using UnityEditor;
using UnityEditor.SceneManagement;
using UnityEngine;

public static class CreateInteriorPrototypeScene
{
    [MenuItem("Real World/Create Interior Prototype Scene")]
    public static void CreateScene()
    {
        Directory.CreateDirectory("Assets/Scenes");

        var scene = EditorSceneManager.NewScene(NewSceneSetup.EmptyScene, NewSceneMode.Single);

        GameObject bootstrap = new GameObject("Interior Bootstrap");
        var builder = bootstrap.AddComponent<InteriorSceneBuilder>();
        builder.BuildPrototype();
        builder.enabled = false;
        bootstrap.AddComponent<InteriorWebBridge>();

        GameObject light = new GameObject("Directional Light");
        var directionalLight = light.AddComponent<Light>();
        directionalLight.type = LightType.Directional;
        directionalLight.intensity = 0.45f;
        directionalLight.color = new Color(1.0f, 0.92f, 0.78f);
        directionalLight.shadows = LightShadows.Soft;
        light.transform.rotation = Quaternion.Euler(58f, -35f, 0f);

        RenderSettings.ambientMode = UnityEngine.Rendering.AmbientMode.Flat;
        RenderSettings.ambientLight = new Color(0.42f, 0.40f, 0.34f);

        EditorSceneManager.SaveScene(scene, "Assets/Scenes/SemidetachedInterior.unity");
        Debug.Log("Created Assets/Scenes/SemidetachedInterior.unity.");
    }
}
