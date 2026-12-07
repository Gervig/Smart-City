db = db.getSiblingDB("smart_city");
db.createView("citizens_restricted", "citizens", [{ $project: { "jobs.salary": 0 } }]);