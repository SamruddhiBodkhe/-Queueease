/** @type {import('tailwindcss').Config} */
export default {
  content: ["./index.html", "./src/**/*.{ts,tsx}"],
  theme: {
    extend: {
      colors: {
        canvas: "#F3F8F8",
        ink: "#12343B",
        muted: "#4A6670",
        teal: { DEFAULT: "#0E7C7B", light: "#DDF1F0" },
        mist: "#E6EFFB",
        sand: "#FFF6E0",
      },
      fontFamily: {
        sans: ["Inter", "system-ui", "sans-serif"],
      },
      boxShadow: {
        card: "0 10px 30px rgba(18, 52, 59, 0.06)",
      },
    },
  },
  plugins: [],
};
