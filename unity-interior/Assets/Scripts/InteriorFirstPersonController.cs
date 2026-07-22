using System.Globalization;
using UnityEngine;

[RequireComponent(typeof(CharacterController))]
public class InteriorFirstPersonController : MonoBehaviour
{
    [SerializeField] private Camera playerCamera;
    [SerializeField] private float moveSpeed = 2.6f;
    [SerializeField] private float lookSpeed = 1.8f;
    [SerializeField] private float keyboardTurnSpeed = 105f;
    [SerializeField] private float gravity = -18f;

    private CharacterController controller;
    private float pitch;
    private float verticalVelocity;

    private void Awake()
    {
        controller = GetComponent<CharacterController>();
        if (playerCamera == null)
        {
            playerCamera = GetComponentInChildren<Camera>();
        }

        ApplyDebugSpawn();
    }

    private void Update()
    {
        HandleLook();
        HandleMove();
        HandleDoorClick();

        if (Input.GetKeyDown(KeyCode.Escape))
        {
            InteriorWebBridge.ExitInterior();
        }
    }

    private void HandleLook()
    {
        if (Input.GetMouseButtonDown(0))
        {
            Cursor.lockState = CursorLockMode.Locked;
            Cursor.visible = false;
        }

        float keyboardYaw = 0f;
        if (Input.GetKey(KeyCode.Q) || Input.GetKey(KeyCode.LeftArrow))
        {
            keyboardYaw -= keyboardTurnSpeed * Time.deltaTime;
        }
        if (Input.GetKey(KeyCode.E) || Input.GetKey(KeyCode.RightArrow))
        {
            keyboardYaw += keyboardTurnSpeed * Time.deltaTime;
        }

        float yaw = Input.GetAxis("Mouse X") * lookSpeed + keyboardYaw;
        pitch -= Input.GetAxis("Mouse Y") * lookSpeed;
        pitch = Mathf.Clamp(pitch, -82f, 82f);

        transform.Rotate(Vector3.up * yaw);
        if (playerCamera != null)
        {
            playerCamera.transform.localRotation = Quaternion.Euler(pitch, 0f, 0f);
        }
    }

    private void HandleMove()
    {
        Vector3 move =
            transform.right * Input.GetAxisRaw("Horizontal") +
            transform.forward * Input.GetAxisRaw("Vertical");

        if (move.sqrMagnitude > 1f)
        {
            move.Normalize();
        }

        if (controller.isGrounded && verticalVelocity < 0f)
        {
            verticalVelocity = -1f;
        }

        verticalVelocity += gravity * Time.deltaTime;
        Vector3 velocity = move * moveSpeed + Vector3.up * verticalVelocity;
        controller.Move(velocity * Time.deltaTime);
    }

    private void HandleDoorClick()
    {
        if (!Input.GetMouseButtonDown(0) || playerCamera == null)
        {
            return;
        }

        Ray ray = playerCamera.ViewportPointToRay(new Vector3(0.5f, 0.5f, 0f));
        if (!Physics.Raycast(ray, out RaycastHit hit, 2.6f, Physics.DefaultRaycastLayers, QueryTriggerInteraction.Collide))
        {
            return;
        }

        if (hit.collider.CompareTag("Finish") || hit.collider.name.Contains("entry door"))
        {
            InteriorWebBridge.ExitInterior();
        }
    }

    private void ApplyDebugSpawn()
    {
        if (TryGetDebugFloat("testX", out float x) && TryGetDebugFloat("testZ", out float z))
        {
            transform.position = new Vector3(x, GetDebugFloat("testY", transform.position.y), z);
        }

        transform.rotation = Quaternion.Euler(0f, GetDebugFloat("testYaw", transform.eulerAngles.y), 0f);
        pitch = GetDebugFloat("testPitch", pitch);
        if (playerCamera != null)
        {
            playerCamera.transform.localRotation = Quaternion.Euler(pitch, 0f, 0f);
        }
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
