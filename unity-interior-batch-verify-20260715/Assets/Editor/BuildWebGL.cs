using System.IO;
using UnityEditor;

public static class BuildWebGL
{
    [MenuItem("Real World/Build WebGL To App")]
    public static void Build()
    {
        CreateInteriorPrototypeScene.CreateScene();

        string outputPath = Path.GetFullPath("../real/public/unity-interior");
        Directory.CreateDirectory(outputPath);

        var options = new BuildPlayerOptions
        {
            scenes = new[] { "Assets/Scenes/SemidetachedInterior.unity" },
            locationPathName = outputPath,
            target = BuildTarget.WebGL,
            options = BuildOptions.None
        };

        var report = BuildPipeline.BuildPlayer(options);
        if (report.summary.result != UnityEditor.Build.Reporting.BuildResult.Succeeded)
        {
            throw new System.Exception($"WebGL build failed: {report.summary.result}");
        }
    }
}
