document.addEventListener("click", function(e) {
if (e.target && e.target.id === "register-submit") {
    const name = document.getElementById("userName").value;
    const email = document.getElementById("email").value;
    const password = document.getElementById("password").value;
    const confirmPassword = document.getElementById("confirmPassword").value;
    const firstName = document.getElementById("firstName").value;
    const lastName = document.getElementById("lastName").value;

    if (password !== confirmPassword) {
        alert("Passwords do not match!");
        return;
    }

    const data = {
        userName: name,
        email: email,
        password: password,
        firstName: firstName,
        lastName: lastName
    };

    fetch("/register", {
        method: "POST",
        headers: {
            "Content-Type": "application/json"
        },
        body: JSON.stringify(data)
    })
    .then(async response => {
        const body = await response.text();

        if (response.ok && body === "201") {
            const returnTo = window.APP_CONFIG && window.APP_CONFIG.returnTo
                ? "?returnTo=" + encodeURIComponent(window.APP_CONFIG.returnTo)
                : "";
            window.location.href = "/registration-success" + returnTo;
        } else {
            throw new Error(body ? "Registration failed: " + body : "Registration failed");
        }
    })
    .catch(error => {
        alert(error.message);
    });
}
});
