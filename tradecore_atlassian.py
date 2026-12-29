"""Preview: python3 tradecore_atlassian.py
Set ATLASSIAN_SITE (e.g. https://team.atlassian.net), JIRA_PROJECT,
CONFLUENCE_SPACE_ID (numeric), ATLASSIAN_EMAIL and ATLASSIAN_API_TOKEN.
Use --publish once in a test site to create a Jira Task and a Confluence
Cloud page. Check for partial success before retrying to avoid duplicates.
Assumes the project supports Task with no extra required fields.
"""
import base64
import json
import os
import sys
import urllib.request as http
from urllib.parse import urlsplit


def publish(url, payload, method='POST'):
    if sys.argv[1:] == []:
        print(method, url, json.dumps(payload, indent=2))
        return
    if sys.argv[1:] != ['--publish']:
        sys.exit('Run without flags for preview or use --publish')
    if urlsplit(url).scheme != 'https' or not allowed(urlsplit(url).hostname or ''):
        sys.exit('Check the target environment URL')
    request = http.Request(url, data=json.dumps(payload).encode(), method=method,
                           headers={'Authorization': authorization(), 'Content-Type': 'application/json'})
    # Never forward credentials through redirects.
    opener = http.build_opener(NoRedirect())
    with opener.open(request, timeout=20) as response:
        print(method, response.status, url)


class NoRedirect(http.HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def allowed(host):
    return host.endswith('.atlassian.net')


def authorization():
    pair = os.environ['ATLASSIAN_EMAIL'] + ':' + os.environ['ATLASSIAN_API_TOKEN']
    return 'Basic ' + base64.b64encode(pair.encode()).decode()


if __name__ == '__main__':
    site = os.getenv('ATLASSIAN_SITE', 'https://example.atlassian.net').rstrip('/')
    project = os.getenv('JIRA_PROJECT', 'DEMO')
    space = os.getenv('CONFLUENCE_SPACE_ID', '0')
    if sys.argv[1:] and (not space.isdigit() or int(space) < 1 or not os.getenv('JIRA_PROJECT') or not os.getenv('ATLASSIAN_SITE')):
        sys.exit('Set the site, Jira project and numeric Confluence space ID')
    publish(site + '/rest/api/3/issue', {'fields': {
        'project': {'key': project}, 'issuetype': {'name': 'Task'},
        'summary': 'TradeCore QA - verify order replay and settlement',
        'labels': ['tradecore-qa']}})
    plan = '''<h2>Sprint goal</h2><p>Prevent duplicate orders and settlement.</p>
    <ol><li>Day 1: record available cash, submit a limit buy and replay it with the same account and idempotency key. Expect the same order ID and one reservation.</li>
    <li>Day 2: match a sell order. After settlement confirm one ledger entry per side and reconcile cash and inventory.</li>
    <li>Release: check gateway health and repeat the smoke test on synthetic accounts. Block release on any duplicate debit.</li></ol>
    <p>Record build, expected and actual balances and trace ID in Jira. Assign a reviewer and rerun the failing case after correction.</p>'''
    publish(site + '/wiki/api/v2/pages', {'spaceId': space, 'status': 'current',
            'title': 'TradeCore - Order replay QA plan',
            'body': {'representation': 'storage', 'value': plan}})
