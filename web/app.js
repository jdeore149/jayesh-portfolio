document.addEventListener("DOMContentLoaded", () => {
  const yearEl = document.getElementById("year");
  if (yearEl) {
    yearEl.textContent = String(new Date().getFullYear());
  }

  const printBtn = document.getElementById("printBtn");
  if (printBtn) {
    printBtn.addEventListener("click", () => window.print());
  }

  checkJavaServerHealth();
  setupCopyButtons();
  setupContactForm();
  setupActiveNavHighlight();
  setupPhotoModal();
});

async function checkJavaServerHealth() {
  const statusEl = document.getElementById("serverStatus");
  if (!statusEl) return;

  try {
    const res = await fetch("/api/health");
    if (!res.ok) throw new Error("Health endpoint unavailable");
    const data = await res.json();
    statusEl.classList.add("online");
    const dbLabel = data.supabase === "connected" ? "Supabase Connected" : "Supabase Pending (.env)";
    statusEl.innerHTML = `<span class="status-indicator" aria-hidden="true"></span><span>${escapeHtml(data.runtime || "Java Server")} &middot; ${dbLabel}</span>`;
  } catch {
    statusEl.innerHTML = `<span class="status-indicator" aria-hidden="true"></span><span>Static Preview Mode (Start Java server for live API)</span>`;
  }
}

function setupCopyButtons() {
  document.querySelectorAll(".copy-btn").forEach((button) => {
    button.addEventListener("click", async () => {
      const text = button.getAttribute("data-copy");
      if (!text) return;

      const original = button.textContent;
      try {
        await navigator.clipboard.writeText(text);
        button.textContent = "Copied";
      } catch {
        button.textContent = "Select & Copy";
      }
      setTimeout(() => {
        button.textContent = original;
      }, 1800);
    });
  });
}

function setupContactForm() {
  const form = document.getElementById("contactForm");
  const feedback = document.getElementById("formFeedback");
  const submitBtn = document.getElementById("submitBtn");
  if (!form || !feedback || !submitBtn) return;

  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    feedback.textContent = "";
    feedback.className = "form-feedback";

    const name = form.name.value.trim();
    const email = form.email.value.trim();
    const subject = form.subject.value.trim();
    const message = form.message.value.trim();

    if (!name || !email || !message) {
      feedback.textContent = "Please fill in your name, email, and message.";
      feedback.classList.add("error");
      return;
    }

    submitBtn.disabled = true;
    submitBtn.textContent = "Sending...";

    try {
      const response = await fetch("/api/contact", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ name, email, subject, message })
      });
      const result = await response.json();

      if (!response.ok) {
        throw new Error(result.error || "Unable to send inquiry.");
      }

      feedback.textContent = result.message || "Inquiry sent successfully.";
      feedback.classList.add("success");
      form.reset();
    } catch (error) {
      feedback.textContent = error.message || "Could not connect to the Java server.";
      feedback.classList.add("error");
    } finally {
      submitBtn.disabled = false;
      submitBtn.textContent = "Send Message";
    }
  });
}

function setupActiveNavHighlight() {
  const links = Array.from(document.querySelectorAll(".nav-links a"));
  const sections = links
    .map((link) => document.querySelector(link.getAttribute("href")))
    .filter(Boolean);

  if (!sections.length || !("IntersectionObserver" in window)) return;

  const observer = new IntersectionObserver(
    (entries) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) continue;
        const id = `#${entry.target.id}`;
        links.forEach((link) => {
          link.classList.toggle("active", link.getAttribute("href") === id);
        });
      }
    },
    { rootMargin: "-35% 0px -55% 0px" }
  );

  sections.forEach((section) => observer.observe(section));
}

function setupPhotoModal() {
  const modal = document.getElementById("photoModal");
  const triggers = document.querySelectorAll(".photo-trigger");
  if (!modal || !triggers.length) return;

  const openModal = () => {
    modal.hidden = false;
    document.body.style.overflow = "hidden";
  };

  const closeModal = () => {
    modal.hidden = true;
    document.body.style.overflow = "";
  };

  triggers.forEach((trigger) => {
    trigger.addEventListener("click", (event) => {
      event.preventDefault();
      event.stopPropagation();
      if (modal.hidden) {
        openModal();
      } else {
        closeModal();
      }
    });
  });

  modal.addEventListener("click", closeModal);

  document.addEventListener("keydown", (event) => {
    if (event.key === "Escape" && !modal.hidden) {
      closeModal();
    }
  });
}

function escapeHtml(value) {
  return String(value)
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#039;");
}
