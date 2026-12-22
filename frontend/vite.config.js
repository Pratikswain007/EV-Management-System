export default {
  server: {
    proxy: {
      "/api/": process.env.BACKEND_URL || "http://localhost:8080",
    },
  },
};
