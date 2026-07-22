mergeInto(LibraryManager.library, {
  NotifyUnityInteriorReady: function () {
    window.parent.postMessage({ type: "unityInteriorReady" }, window.location.origin);
  },
  NotifyUnityInteriorExit: function () {
    window.parent.postMessage({ type: "exitUnityInterior" }, window.location.origin);
  }
});
