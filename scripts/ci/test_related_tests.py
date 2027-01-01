import io
import os
import subprocess
import tempfile
import unittest
from contextlib import redirect_stderr, redirect_stdout
from pathlib import Path
from unittest import mock

import related_tests as related

BASE = "f2r/tutor_solution/private_tutor_solution_back/"
M, T = related.MAIN + BASE, related.TEST + BASE
PKG = BASE.replace("/", ".")
SOURCES = {
    M + "domain/points/PointService.java": "class PointService {}",
    M + "domain/shop/Shop.java": "class Shop { PointService points; }",
    M + "domain/shop/ShopPage.java": 'class ShopPage { String view() { return "shop/list"; } String css = "shop_list.css"; }',
    T + "domain/points/PointServiceTest.java": "class PointServiceTest { PointService service; }",
    T + "domain/points/PointMySqlTest.java": "@SpringBootTest class PointMySqlTest {}",
    T + "domain/shop/ShopTest.java": "class ShopTest { Shop shop; }",
    T + "domain/shop/ShopPageTest.java": "class ShopPageTest { ShopPage page; }",
    T + "domain/music/MusicTest.java": "class MusicTest { Music music; }",
    T + "config/HomepageAccessMySqlTest.java": "@SpringBootTest class HomepageAccessMySqlTest {}",
    T + "config/FlywayCleanMySqlTest.java": "class FlywayCleanMySqlTest {}",
}
FILTERS = [path[len(related.TEST):-5].replace("/", ".") for path in SOURCES if path.startswith(related.TEST)]


def short(chosen):
    return sorted(name.rsplit(".", 1)[-1] for name in chosen)


class SelectTest(unittest.TestCase):
    def test_changed_class_runs_its_tests_and_the_tests_of_classes_using_it(self):
        # given
        changed = [M + "domain/points/PointService.java"]
        # when
        chosen, why = related.select(changed, SOURCES, FILTERS)
        # then
        self.assertIsNone(why)
        self.assertEqual(["HomepageAccessMySqlTest", "PointMySqlTest", "PointServiceTest", "ShopTest"], short(chosen))

    def test_changed_screen_file_runs_tests_of_the_class_that_names_it(self):
        # given
        changed = ["src/main/resources/static/css/shop_list.css"]
        # when
        chosen, _ = related.select(changed, SOURCES, FILTERS)
        # then
        self.assertEqual(["HomepageAccessMySqlTest", "ShopPageTest"], short(chosen))

    def test_migration_runs_schema_tests(self):
        # given
        changed = [related.MIGRATION + "migration/V9999__shop.sql"]
        # when
        chosen, _ = related.select(changed, SOURCES, FILTERS)
        # then
        self.assertEqual(["FlywayCleanMySqlTest"], short(chosen))

    def test_documents_and_phone_app_run_nothing(self):
        # given
        changed = ["docs/API.md", "mobile/codi/android/app/build.gradle", "README.md"]
        # when
        chosen, why = related.select(changed, SOURCES, FILTERS)
        # then
        self.assertEqual(([], None), (chosen, why))

    def test_build_settings_shared_config_and_unknown_files_run_everything(self):
        for path in ("build.gradle", M + "config/SecurityConfig.java", related.RESOURCE + "application.yaml", related.WORKFLOW, "Dockerfile"):
            with self.subTest(path):
                # given / when
                chosen, why = related.select(["docs/API.md", path], SOURCES, FILTERS)
                # then
                self.assertEqual((FILTERS, path), (chosen, why))

    def test_changed_test_itself_runs(self):
        # given / when
        chosen, _ = related.select([T + "domain/music/MusicTest.java"], SOURCES, FILTERS)
        # then
        self.assertEqual(["MusicTest"], short(chosen))


class CommandTest(unittest.TestCase):
    def test_rule_with_method_or_star_matches_its_class(self):
        # given
        name = PKG + "domain.points.PointServiceTest"
        # when / then
        self.assertTrue(related.matches(name + ".givenX_whenY", name))
        self.assertTrue(related.matches("*PointServiceTest", name))
        self.assertFalse(related.matches("*ShopTest", name))

    def test_keep_drops_only_unchosen_rules(self):
        # given
        command = ["./gradlew", "test", "--tests", "A", "--no-daemon", "--tests", "B"]
        # when
        kept = related.keep(command, {"B"})
        # then
        self.assertEqual(["./gradlew", "test", "--no-daemon", "--tests", "B"], kept)

    def test_rules_in_the_real_workflow_are_found_for_both_jobs(self):
        # given
        workflow = (Path(__file__).parents[2] / related.WORKFLOW).read_text(encoding="utf-8")
        # when
        counts = [len(related.job_rules(workflow, job)) for job in ("build", "mysql-integration-test")]
        # then
        self.assertGreater(counts[0], 300)
        self.assertGreater(counts[1], 50)

    def test_nothing_related_still_compiles(self):
        # given
        command = ["run", "--", "./gradlew", "test", "--no-daemon", "--tests", "A"]
        with mock.patch.object(related, "changes", return_value=["docs/API.md"]), mock.patch.object(related, "java_sources", return_value={}), \
                mock.patch.object(related.subprocess, "run", return_value=mock.Mock(returncode=0)) as ran, redirect_stdout(io.StringIO()), redirect_stderr(io.StringIO()):
            # when
            code = related.main(command)
        # then
        self.assertEqual(0, code)
        ran.assert_called_once_with(["./gradlew", "testClasses", "--no-daemon"])

    def test_failed_tests_fail_the_step(self):
        # given
        with mock.patch.object(related, "changes", return_value=None), \
                mock.patch.object(related.subprocess, "run", return_value=mock.Mock(returncode=1)) as ran, redirect_stderr(io.StringIO()):
            # when
            code = related.main(["run", "--", "./gradlew", "test", "--tests", "A"])
        # then
        self.assertEqual(1, code)
        ran.assert_called_once_with(["./gradlew", "test", "--tests", "A"])


class ChangesTest(unittest.TestCase):
    def test_main_push_runs_everything(self):
        # given
        with mock.patch.dict(os.environ, {"GITHUB_EVENT_NAME": "push"}):
            # when / then
            self.assertIsNone(related.changes())
            self.assertTrue(related.makes_tools(None))

    def test_pull_request_lists_added_deleted_and_korean_named_files(self):
        # given
        with tempfile.TemporaryDirectory() as folder:
            def git(*words):
                subprocess.run(["git", "-C", folder, "-c", "user.name=t", "-c", "user.email=t@t", *words], check=True, capture_output=True)
            git("init")
            Path(folder, "old.txt").write_text("1")
            git("add", "."), git("commit", "-m", "1")
            Path(folder, "old.txt").unlink()
            Path(folder, "새 글.md").write_text("2")
            git("add", "-A"), git("commit", "-m", "2")
            here = os.getcwd()
            os.chdir(folder)
            try:
                with mock.patch.dict(os.environ, {"GITHUB_EVENT_NAME": "pull_request"}):
                    # when
                    changed = related.changes()
            finally:
                os.chdir(here)
        # then
        self.assertEqual(["old.txt", "새 글.md"], sorted(changed))

    def test_wiki_and_scripts_make_tools_but_java_does_not(self):
        # given / when / then
        self.assertTrue(related.makes_tools(["problem-generator/wiki-src/src/App.tsx"]))
        self.assertTrue(related.makes_tools(["build.gradle"]))
        self.assertFalse(related.makes_tools([M + "domain/shop/Shop.java"]))


if __name__ == "__main__":
    unittest.main()
