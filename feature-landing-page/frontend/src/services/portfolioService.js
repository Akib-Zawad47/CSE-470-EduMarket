import axios from "axios";

const DEFAULT_API = typeof window !== "undefined" && window.location.hostname !== "localhost"
  ? "https://cse-470-edumarket.onrender.com"
  : "http://localhost:8080";
const BASE_URL = (import.meta.env.VITE_API_URL || DEFAULT_API).replace(/\/$/, "");
const API_BASE = `${BASE_URL}/api/public/instructors`;

// Direct Supabase PostgreSQL Data API (0ms spin-up, queries the live PostgreSQL database directly)
const SUPABASE_URL = "https://jvpjyptnrslljoiwxopw.supabase.co/rest/v1";
const SUPABASE_KEY =
  "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Imp2cGp5cHRucnNsbGpvaXd4b3B3Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTQ5OTg1NzMsImV4cCI6MjExMDU3NDU3M30.mT0Zd9DXwFRuX9p9f2xBVqzVEEFZoy5dNI_SY5hUY0s";

const sbHeaders = {
  apikey: SUPABASE_KEY,
  Authorization: `Bearer ${SUPABASE_KEY}`,
  "Content-Type": "application/json",
};

export async function fetchInstructors(search = "") {
  try {
    const [instRes, usersRes, coursesRes, reviewsRes, enrollRes] = await Promise.all([
      axios.get(`${SUPABASE_URL}/instructors`, {
        headers: sbHeaders,
        params: { select: "user_id,bio,avg_rating" },
      }),
      axios.get(`${SUPABASE_URL}/users`, {
        headers: sbHeaders,
        params: { select: "user_id,name" },
      }),
      axios.get(`${SUPABASE_URL}/courses`, {
        headers: sbHeaders,
        params: { select: "course_id,instructor_id" },
      }),
      axios.get(`${SUPABASE_URL}/reviews`, {
        headers: sbHeaders,
        params: { select: "course_id,rating" },
      }),
      axios.get(`${SUPABASE_URL}/enrollments`, {
        headers: sbHeaders,
        params: { select: "course_id,student_id,status" },
      }),
    ]);

    const userMap = {};
    for (const u of usersRes.data || []) userMap[u.user_id] = u.name;

    const courses = coursesRes.data || [];
    const reviews = reviewsRes.data || [];
    const enrollments = enrollRes.data || [];

    const term = (search || "").trim().toLowerCase();

    const list = (instRes.data || [])
      .map((inst) => {
        const name = userMap[inst.user_id] || `Instructor #${inst.user_id}`;
        const instCourseIds = new Set(
          courses.filter((c) => c.instructor_id === inst.user_id).map((c) => c.course_id)
        );
        const instReviews = reviews.filter((r) => instCourseIds.has(r.course_id));
        const avgRating =
          instReviews.length > 0
            ? Number(
                (
                  instReviews.reduce((s, r) => s + Number(r.rating), 0) / instReviews.length
                ).toFixed(2)
              )
            : Number(inst.avg_rating || 0);
        const studentSet = new Set(
          enrollments
            .filter(
              (e) =>
                instCourseIds.has(e.course_id) &&
                (e.status === "ACTIVE" || e.status === "COMPLETED")
            )
            .map((e) => e.student_id)
        );
        return {
          instructorId: inst.user_id,
          name,
          bio: inst.bio || "",
          avgRating,
          reviewCount: instReviews.length,
          studentCount: studentSet.size,
          courseCount: instCourseIds.size,
        };
      })
      .filter((i) => !term || i.name.toLowerCase().includes(term))
      .sort((a, b) => b.avgRating - a.avgRating || b.reviewCount - a.reviewCount);

    return list;
  } catch {
    const response = await axios.get(API_BASE, { params: { search } });
    return response.data;
  }
}

export async function fetchPortfolio(instructorId) {
  const id = Number(instructorId);
  try {
    const [allInst, coursesRes, reviewsRes, enrollRes, usersRes] = await Promise.all([
      fetchInstructors(""),
      axios.get(`${SUPABASE_URL}/courses`, {
        headers: sbHeaders,
        params: {
          instructor_id: `eq.${id}`,
          select: "course_id,title,description,level,price,created_at",
          order: "course_id.asc",
        },
      }),
      axios.get(`${SUPABASE_URL}/reviews`, {
        headers: sbHeaders,
        params: { select: "review_id,student_id,course_id,rating,comment,review_date" },
      }),
      axios.get(`${SUPABASE_URL}/enrollments`, {
        headers: sbHeaders,
        params: { select: "course_id,student_id,status" },
      }),
      axios.get(`${SUPABASE_URL}/users`, {
        headers: sbHeaders,
        params: { select: "user_id,name" },
      }),
    ]);

    const profile = allInst.find((i) => Number(i.instructorId) === id) || {
      instructorId: id,
      name: "Instructor",
      bio: "",
      avgRating: 0,
      reviewCount: 0,
      studentCount: 0,
      courseCount: 0,
    };

    const userMap = {};
    for (const u of usersRes.data || []) userMap[u.user_id] = u.name;

    const reviews = reviewsRes.data || [];
    const enrollments = enrollRes.data || [];
    const courseTitleMap = {};

    const courses = (coursesRes.data || []).map((c) => {
      courseTitleMap[c.course_id] = c.title;
      const cRevs = reviews.filter((r) => r.course_id === c.course_id);
      const avgRating =
        cRevs.length > 0
          ? Number(
              (cRevs.reduce((s, r) => s + Number(r.rating), 0) / cRevs.length).toFixed(2)
            )
          : 0;
      const studentCount = enrollments.filter(
        (e) =>
          e.course_id === c.course_id &&
          (e.status === "ACTIVE" || e.status === "COMPLETED")
      ).length;
      return {
        courseId: c.course_id,
        title: c.title,
        description: c.description,
        level: c.level,
        price: Number(c.price),
        avgRating,
        reviewCount: cRevs.length,
        studentCount,
      };
    });

    const instCourseIds = new Set(courses.map((c) => c.courseId));
    const recentReviews = reviews
      .filter((r) => instCourseIds.has(r.course_id))
      .sort((a, b) => new Date(b.review_date) - new Date(a.review_date))
      .map((r) => ({
        studentName: userMap[r.student_id] || "Student",
        rating: r.rating,
        comment: r.comment,
        reviewDate: r.review_date,
        courseTitle: courseTitleMap[r.course_id] || "Course",
      }));

    return {
      instructor: profile,
      courses,
      recentReviews,
    };
  } catch {
    const response = await axios.get(`${API_BASE}/${instructorId}`);
    return response.data;
  }
}

export async function updateInstructorProfile(instructorId, data) {
  const id = Number(instructorId);
  try {
    if (data.name || data.phone) {
      const userPatch = {};
      if (data.name) userPatch.name = data.name;
      if (data.phone) userPatch.phone = data.phone;
      await axios.patch(`${SUPABASE_URL}/users`, userPatch, {
        headers: sbHeaders,
        params: { user_id: `eq.${id}` },
      });
    }
    if (data.bio !== undefined) {
      await axios.patch(
        `${SUPABASE_URL}/instructors`,
        { bio: data.bio },
        {
          headers: sbHeaders,
          params: { user_id: `eq.${id}` },
        }
      );
    }
    axios.put(`${API_BASE}/${id}`, data, { timeout: 4000 }).catch(() => {});
    const updated = await fetchPortfolio(id);
    return updated.instructor;
  } catch {
    const response = await axios.put(`${API_BASE}/${instructorId}`, data);
    return response.data;
  }
}
